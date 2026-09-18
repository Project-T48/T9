package com.projectt48.T9.service;

import com.projectt48.T9.enums.Length;
import com.projectt48.T9.functions.IdUtil;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.records.DnsUpdateResult;

import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.service.CloudflareHttpClient;
import com.projectt48.T9.interfaces.ConfigurationService;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.CloudflareConf;
import jakarta.validation.constraints.NotNull;

public class CloudflareConfigService implements ConfigurationService<CloudflareConf> {

    /** Délai des appels à l'API Cloudflare lors de la création ou de la modification d'une configuration. */
    public static final int REGISTRAR_TIMEOUT_MS = 30_000;

    public enum Outcome {
        CREATED, UPDATED, ALREADY_EXISTS, NOT_FOUND, INVALID_CREDENTIALS
    }

    /** @param idConf la configuration créée, modifiée ou déjà existante ; {@code null} sinon */
    public record Result(Outcome outcome, String idConf) {
    }

    /**
     * Crée une configuration : vérifie les identifiants auprès de Cloudflare, refuse une zone déjà
     * enregistrée, puis enregistre la zone, ses entrées DNS et la configuration.
     */
    public Result create(@NotNull String idUser, @NotNull String zoneId, @NotNull String token) {
        final CloudflareConf conf = new CloudflareConf();
        conf.setIdRegister(getTargetRegisterId());
        conf.setZoneId(zoneId.trim());
        conf.setTokenAuth(token.trim());
        try {
            if (!credentialsAccepted(conf)) return new Result(Outcome.INVALID_CREDENTIALS, null);
            final String existing = findExistingConfigId(idUser, conf);
            if (existing != null) return new Result(Outcome.ALREADY_EXISTS, existing);

            final String idConf = IdUtil.generate(Length.idMedium);
            final RegisterNormalisedService<CloudflareConf> registrar = new RegisterNormalisedService<>(RegisterNormalised.CloudFlare);
            registrar.createConfigurationDNS(idUser, idConf, conf, zoneRecords(idUser, conf));
            registrar.setConfigurationConf(idUser, idConf, conf);
            // tout est enregistré : la première mise à jour trouve désormais la configuration
            UpdateService.getInstanceUpdateService().updateConfigurationNow(idUser, idConf);
            return new Result(Outcome.CREATED, idConf);
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /**
     * Remplace le jeton d'une configuration existante — la zone ne change pas — et recharge ses
     * entrées DNS. Les nouveaux identifiants sont vérifiés avant tout enregistrement.
     */
    public Result update(@NotNull String idUser, @NotNull CloudflareConf conf) {
        try {
            final String idConf = findExistingConfigId(idUser, conf);
            if (idConf == null) return new Result(Outcome.NOT_FOUND, null);
            if (!credentialsAccepted(conf)) return new Result(Outcome.INVALID_CREDENTIALS, idConf);

            final RegisterNormalisedService<CloudflareConf> registrar = new RegisterNormalisedService<>(RegisterNormalised.CloudFlare);
            // la zone est lue avant d'enregistrer le jeton : une lecture échouée ne laisse pas un jeton
            // neuf associé à des entrées d'avant
            final DnsList records = zoneRecords(idUser, conf);
            registrar.setConfigurationConf(idUser, idConf, conf);
            registrar.replaceConfigurationDNS(idUser, conf, records);
            UpdateService.getInstanceUpdateService().updateConfigurationNow(idUser, idConf);
            return new Result(Outcome.UPDATED, idConf);
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /**
     * Le jeton donne-t-il accès à la zone ? Sur le code HTTP, et non plus sur la présence de « 403 » ou
     * « 404 » dans la réponse : un 401 passait, et une réponse valide contenant ces chiffres échouait.
     */
    private static boolean credentialsAccepted(CloudflareConf conf) throws Exception {
        final int status = CloudflareHttpClient.verifyCloudFlare(conf.getTokenAuth(), conf.getZoneId(), REGISTRAR_TIMEOUT_MS);
        return status >= 200 && status < 300;
    }

    private static DnsList zoneRecords(String idUser, CloudflareConf conf) throws Exception {
        return CloudflareHttpClient.getInfoCloudFlare(SettingService.getConfigurationSetting(idUser).getIpTypeVerify(),
                false, conf, REGISTRAR_TIMEOUT_MS);
    }

    @Override
    public Class<CloudflareConf> getModelClass() {
        return CloudflareConf.class;
    }

    @Override
    public String getTargetRegisterId() {
        return RegisterNormalised.CloudFlare.getValue().getIdRegister();
    }

    @Override
    public String getUniqueKey(CloudflareConf conf) {
        // C'est ici qu'on définit l'unicité logicielle pour Cloudflare
        return conf.getZoneId(); // ou conf.getNameZone() selon tes propriétés
    }

    /**
     * Une configuration absente est un échec, rendu comme tel : l'entrée ne peut pas être mise à jour.
     * Elle était ignorée en silence, si bien qu'une configuration rattachée au registre sans jeton —
     * ce que produisait l'unicité de {@code idUser} — s'affichait synchronisée sans l'être jamais.
     */
    @Override
    public DnsUpdateResult updateDns(@NotNull String idUser, @NotNull String idConf, @NotNull DnsEntry item,
                            boolean permitCreateEntry, String ipV4, String ipV6) throws Exception {
        CloudflareConf cloudflareConf = getConfiguration(idUser, idConf);
        if (cloudflareConf == null) return DnsUpdateResult.failed("configuration Cloudflare introuvable : " + idConf);

        return new CloudflareHttpClient().update(item, cloudflareConf, permitCreateEntry, ipV4, ipV6);
    }
}
