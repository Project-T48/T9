package com.projectt48.T9.service;

import com.projectt48.T9.db.DnsListDataBase;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.Length;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.functions.DnsName;
import com.projectt48.T9.functions.IdUtil;
import com.projectt48.T9.model.CloudflareConf;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.service.CloudflareHttpClient.ZoneRecord;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.stream.Stream;

import static com.projectt48.T9.service.CloudflareConfigService.REGISTRAR_TIMEOUT_MS;

/**
 * Ce qu'une personne demande d'écrire chez Cloudflare pour une entrée DNS : la créer, recréer celle qui a
 * disparu de la zone, régler son TTL et son proxy. Le moteur, lui, ne change que les adresses.
 *
 * <p>Rien ne s'écrit pour un compte qui n'est pas actif dans le service, ni dans une zone qui n'est pas la
 * sienne : la configuration se cherche toujours avec l'identifiant du compte.
 */
public final class CloudflareEntryService {

    public enum Outcome {
        DONE,
        /** Une partie seulement a été acceptée. */
        PARTIAL,
        INVALID_NAME,
        /** Le nom a déjà, dans T9 ou dans la zone, un enregistrement qui empêche la création. */
        NAME_TAKEN,
        NOT_IN_ZONE,
        /** L'adresse publique à écrire est introuvable. */
        NO_ADDRESS,
        REFUSED,
        /** Le moteur traite ce domaine. */
        BUSY,
        ACCOUNT_INACTIVE,
        NOT_FOUND
    }

    /**
     * @param name   le nom complet de l'entrée ; ce qui a été saisi s'il est refusé
     * @param detail la raison d'un refus ; vide sinon
     */
    public record Result(Outcome outcome, String name, String detail) {

        private static Result of(Outcome outcome, String name) {
            return new Result(outcome, name, "");
        }
    }

    private interface Write {
        Result in(CloudflareConf conf) throws Exception;
    }

    /** L'adresse publique d'un compte, IPv4 ou non. Remplacée par les tests, qui n'appellent personne. */
    static BiFunction<String, Boolean, String> publicAddress = (idUser, ipv4) -> new ServiceUtil().fetchPublicIp(idUser, ipv4);

    private static final DnsListDataBase repository = new DnsListDataBase();

    private CloudflareEntryService() {
    }

    // ---------------------------------------------------------------- créer

    /** Crée une entrée dans la zone avec l'adresse publique du moment, et la suit. */
    public static Result create(@NotNull String idUser, @NotNull String idConf, @NotNull String typedName,
                                @NotNull IpSupport families, int ttl, boolean proxied) {
        return write(idUser, idConf, typedName, conf -> {
            final String zone = CloudflareHttpClient.zoneName(conf, REGISTRAR_TIMEOUT_MS);
            if (zone.isEmpty()) return new Result(Outcome.REFUSED, typedName, "zone illisible");
            final String name = DnsName.inZone(typedName, zone).orElse(null);
            if (name == null) return Result.of(Outcome.INVALID_NAME, typedName);

            final boolean known = DnsConfigurationService.getAllConfigurationDNS(idUser, idConf).getDnsList().stream()
                    .anyMatch(entry -> name.equalsIgnoreCase(entry.getSubDomainName()));
            // un CNAME exclut tout autre enregistrement ; un A ou un AAAA mène peut-être à un autre serveur
            if (known || records(conf, name, "A", "AAAA", "CNAME").findAny().isPresent()) return Result.of(Outcome.NAME_TAKEN, name);

            final DnsEntry entry = new DnsEntry();
            entry.setIdSubDomain(IdUtil.generate(Length.idShort));
            entry.setSubDomainName(name);
            entry.setDateCreated(System.currentTimeMillis());
            entry.setIpSupport(families);
            entry.setTtl(ttl);
            entry.setProxied(proxied);
            final Result result = createRecords(idUser, conf, entry, families(families));
            if (!entry.getRecordTypeList().isEmpty()) follow(idUser, idConf, zone, entry);
            return result;
        });
    }

    /**
     * Remet dans la zone les enregistrements d'une entrée qui les a perdus, avec ses réglages. Son état se met
     * à jour au passage suivant du moteur, ou d'une mise à jour demandée.
     */
    public static Result recreate(@NotNull String idUser, @NotNull String idConf, @NotNull DnsEntry shown) {
        final String name = shown.getSubDomainName();
        return write(idUser, idConf, name, conf -> {
            final DnsEntry entry = DnsConfigurationService.getConfigurationDNS(idUser, idConf, shown.getIdSubDomain());
            if (entry == null) return Result.of(Outcome.NOT_FOUND, name);
            final List<String> present = records(conf, name, "A", "AAAA", "CNAME").map(ZoneRecord::type).toList();
            final List<IpSupport> missing = families(entry.getIpSupport()).stream().filter(family -> !present.contains(type(family))).toList();
            if (present.contains("CNAME") || missing.isEmpty()) return Result.of(Outcome.NAME_TAKEN, name);
            entry.setRecordTypeList(new ArrayList<>());
            return createRecords(idUser, conf, entry, missing);
        });
    }

    /** Une adresse introuvable arrête tout avant le premier enregistrement ; un refus garde ceux déjà acceptés. */
    private static Result createRecords(String idUser, CloudflareConf conf, DnsEntry entry, List<IpSupport> families) throws Exception {
        final Map<IpSupport, String> addresses = new EnumMap<>(IpSupport.class);
        for (IpSupport family : families) {
            final String address = publicAddress.apply(idUser, family == IpSupport.IPV4);
            if (address == null || address.isEmpty()) {
                return new Result(Outcome.NO_ADDRESS, entry.getSubDomainName(), family == IpSupport.IPV4 ? "IPv4" : "IPv6");
            }
            addresses.put(family, address);
        }
        final List<String> refusals = new ArrayList<>();
        for (Map.Entry<IpSupport, String> wanted : addresses.entrySet()) {
            final String type = type(wanted.getKey());
            final Optional<String> refusal = CloudflareHttpClient.createRecord(conf, type, entry.getSubDomainName(),
                    wanted.getValue(), entry.getTtl(), entry.isProxied());
            if (refusal.isEmpty()) entry.addRecordType(new RecordType(type, wanted.getValue()));
            else refusals.add(type + " : " + refusal.get());
        }
        if (refusals.isEmpty()) return Result.of(Outcome.DONE, entry.getSubDomainName());
        return new Result(entry.getRecordTypeList().isEmpty() ? Outcome.REFUSED : Outcome.PARTIAL,
                entry.getSubDomainName(), String.join(" ; ", refusals));
    }

    private static void follow(String idUser, String idConf, String zone, DnsEntry entry) {
        final List<RecordType> created = entry.getRecordTypeList();
        // suivre une adresse que Cloudflare vient de refuser mettrait l'entrée en échec, ou la recréerait sans fin
        if (created.size() == 1) entry.setIpSupport("A".equals(created.getFirst().recordRef()) ? IpSupport.IPV4 : IpSupport.IPV6);
        final long now = System.currentTimeMillis();
        entry.getInternalData().setSyncState(SyncState.SYNCED);
        entry.getInternalData().setLastModified(now);
        entry.getInternalData().setLastSyncAt(now);
        try {
            // le domaine d'abord : ses entrées y sont rattachées
            repository.savePrimaryDomain(idUser, idConf, zone);
            repository.saveDns(idUser, idConf, entry);
        } catch (IllegalStateException e) {
            throw new IllegalStateException(entry.getSubDomainName() + " est dans la zone, mais T9 ne l'a pas enregistrée : rechargez la zone", e);
        }
        HistoryService.entryChanged(idUser, entry, String.join(", ", created.stream()
                .map(record -> record.recordRef() + " créé → " + record.recordValue()).toList()));
    }

    // ---------------------------------------------------------------- régler

    /**
     * Règle le TTL et le proxy de tous les enregistrements A et AAAA du nom : Cloudflare les traite ensemble,
     * et un seul derrière le proxy dévoilerait l'adresse que l'autre cache.
     */
    public static Result change(@NotNull String idUser, @NotNull String idConf, @NotNull DnsEntry shown, int ttl, boolean proxied) {
        final String name = shown.getSubDomainName();
        return write(idUser, idConf, name, conf -> {
            final DnsEntry entry = DnsConfigurationService.getConfigurationDNS(idUser, idConf, shown.getIdSubDomain());
            if (entry == null) return Result.of(Outcome.NOT_FOUND, name);
            final List<ZoneRecord> records = records(conf, name, "A", "AAAA").toList();
            if (records.isEmpty()) return Result.of(Outcome.NOT_IN_ZONE, name);

            final List<String> refusals = new ArrayList<>();
            for (ZoneRecord record : records) {
                CloudflareHttpClient.changeRecord(conf, record.id(), ttl, proxied)
                        .ifPresent(refusal -> refusals.add(record.type() + " : " + refusal));
            }
            if (!refusals.isEmpty()) {
                return new Result(refusals.size() == records.size() ? Outcome.REFUSED : Outcome.PARTIAL, name, String.join(" ; ", refusals));
            }
            entry.setTtl(proxied ? 0 : ttl);
            entry.setProxied(proxied);
            repository.saveSettings(idUser, idConf, entry);
            return Result.of(Outcome.DONE, name);
        });
    }

    // ----------------------------------------------------------------

    private static Result write(String idUser, String idConf, String name, Write write) {
        if (ServiceUserService.getUserStatus(idUser) != UserServiceStatus.userEnabled) return Result.of(Outcome.ACCOUNT_INACTIVE, name);
        final CloudflareConf conf = new CloudflareConfigService().getConfiguration(idUser, idConf);
        if (conf == null) return Result.of(Outcome.NOT_FOUND, name);
        return UpdateService.getInstanceUpdateService().whileIdle(idConf, () -> {
            try {
                return write.in(conf);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                throw new IllegalStateException(e.getMessage(), e);
            }
        }).orElse(Result.of(Outcome.BUSY, name));
    }

    private static Stream<ZoneRecord> records(CloudflareConf conf, String name, String... types) throws Exception {
        final List<String> wanted = List.of(types);
        return CloudflareHttpClient.recordsNamed(conf, name, REGISTRAR_TIMEOUT_MS).stream().filter(record -> wanted.contains(record.type()));
    }

    private static List<IpSupport> families(IpSupport support) {
        return support == IpSupport.IPV4_AND_IPV6 ? List.of(IpSupport.IPV4, IpSupport.IPV6) : List.of(support);
    }

    private static String type(IpSupport family) {
        return family == IpSupport.IPV4 ? "A" : "AAAA";
    }
}
