package com.projectt48.T9.service;

import com.projectt48.T9.enums.Length;
import com.projectt48.T9.functions.IdUtil;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.records.DnsUpdateResult;
import com.projectt48.T9.records.PublicAddress;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.records.ZoneChanges;

import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.service.CloudflareHttpClient;
import com.projectt48.T9.interfaces.ConfigurationService;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.CloudflareConf;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public class CloudflareConfigService implements ConfigurationService<CloudflareConf> {

    /** Délai des appels à l'API Cloudflare lors de la création ou de la modification d'une configuration. */
    public static final int REGISTRAR_TIMEOUT_MS = 30_000;

    public enum Outcome {
        READ, CREATED, UPDATED, ALREADY_EXISTS, NOT_FOUND, INVALID_CREDENTIALS
    }

    /**
     * @param idConf  la configuration créée, modifiée ou déjà existante ; {@code null} sinon
     * @param changes ce que le rechargement de la zone a changé dans T9 ; {@code null} s'il n'a pas eu lieu
     */
    public record Result(Outcome outcome, String idConf, ZoneChanges changes) {

        private static Result of(Outcome outcome, String idConf) {
            return new Result(outcome, idConf, null);
        }
    }

    /**
     * Une zone lue chez Cloudflare, rien n'étant encore enregistré.
     *
     * @param records ses entrées ; {@code null} si {@code outcome} n'est pas {@link Outcome#READ}
     */
    public record Zone(Outcome outcome, CloudflareConf conf, DnsList records) {
    }

    /**
     * Lit une zone pour la proposer : vérifie les identifiants, refuse une zone déjà enregistrée. Seules les
     * entrées qui mènent à une adresse que cette machine a déjà eue sont proposées au suivi : les autres
     * mènent peut-être ailleurs, et T9 remplacerait leur adresse. Un nom partagé avec un autre serveur
     * n'est pas proposé non plus : c'est à la personne de le choisir.
     */
    public Zone read(@NotNull String idUser, @NotNull String zoneId, @NotNull String token) {
        final CloudflareConf conf = new CloudflareConf();
        conf.setIdRegister(getTargetRegisterId());
        conf.setZoneId(zoneId.trim());
        conf.setTokenAuth(token.trim());
        try {
            // l'identifiant entre dans l'adresse appelée
            if (!conf.getZoneId().matches("[0-9A-Za-z]+")) return new Zone(Outcome.INVALID_CREDENTIALS, conf, null);
            if (!credentialsAccepted(conf)) return new Zone(Outcome.INVALID_CREDENTIALS, conf, null);
            if (findExistingConfigId(idUser, conf) != null) return new Zone(Outcome.ALREADY_EXISTS, conf, null);

            final DnsList records = zoneRecords(idUser, conf);
            final List<PublicAddress> ours = HistoryService.addresses();
            for (DnsEntry entry : records.getDnsList()) {
                entry.setDomainVerified(!isShared(entry) && entry.getRecordTypeList().stream().anyMatch(record -> ours.stream()
                        .anyMatch(address -> CloudflareHttpClient.sameAddress(address.address(), record.recordValue()))));
            }
            return new Zone(Outcome.READ, conf, records);
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /** Le nom a plusieurs adresses du même type, donc plusieurs serveurs. */
    private static boolean isShared(DnsEntry entry) {
        return entry.getRecordTypeList().stream().map(RecordType::recordRef).distinct().count() < entry.getRecordTypeList().size();
    }

    /** Enregistre une zone lue, avec les choix faits sur ses entrées. Une zone enregistrée entre-temps est refusée. */
    public Result create(@NotNull String idUser, @NotNull Zone zone) {
        try {
            final String existing = findExistingConfigId(idUser, zone.conf());
            if (existing != null) return Result.of(Outcome.ALREADY_EXISTS, existing);

            final String idConf = IdUtil.generate(Length.idMedium);
            final RegisterNormalisedService<CloudflareConf> registrar = new RegisterNormalisedService<>(RegisterNormalised.CloudFlare);
            registrar.createConfigurationDNS(idUser, idConf, zone.conf(), zone.records());
            registrar.setConfigurationConf(idUser, idConf, zone.conf());
            // tout est enregistré : la première mise à jour trouve désormais la configuration
            UpdateService.getInstanceUpdateService().updateConfigurationNow(idUser, idConf);
            return Result.of(Outcome.CREATED, idConf);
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
            if (idConf == null) return Result.of(Outcome.NOT_FOUND, null);
            if (!credentialsAccepted(conf)) return Result.of(Outcome.INVALID_CREDENTIALS, idConf);

            final RegisterNormalisedService<CloudflareConf> registrar = new RegisterNormalisedService<>(RegisterNormalised.CloudFlare);
            // la zone est lue avant d'enregistrer le jeton : une lecture échouée ne laisse pas un jeton
            // neuf associé à des entrées d'avant
            final DnsList records = zoneRecords(idUser, conf);
            registrar.setConfigurationConf(idUser, idConf, conf);
            final ZoneChanges changes = registrar.replaceConfigurationDNS(idUser, conf, records);
            UpdateService.getInstanceUpdateService().updateConfigurationNow(idUser, idConf);
            return new Result(Outcome.UPDATED, idConf, changes);
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /** Recharge les entrées d'une zone avec le jeton en place. */
    public Result reload(@NotNull String idUser, @NotNull String idConf) {
        try {
            final CloudflareConf conf = getConfiguration(idUser, idConf);
            if (conf == null) return Result.of(Outcome.NOT_FOUND, null);
            if (!credentialsAccepted(conf)) return Result.of(Outcome.INVALID_CREDENTIALS, idConf);
            final ZoneChanges changes = new RegisterNormalisedService<CloudflareConf>(RegisterNormalised.CloudFlare)
                    .replaceConfigurationDNS(idUser, conf, zoneRecords(idUser, conf));
            UpdateService.getInstanceUpdateService().updateConfigurationNow(idUser, idConf);
            return new Result(Outcome.UPDATED, idConf, changes);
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
