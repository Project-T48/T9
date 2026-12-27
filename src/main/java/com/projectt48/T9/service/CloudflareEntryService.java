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
import com.projectt48.T9.service.CloudflareHttpClient.Refusal;
import com.projectt48.T9.service.CloudflareHttpClient.ZoneRecord;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.stream.Stream;

import static com.projectt48.T9.service.CloudflareConfigService.REGISTRAR_TIMEOUT_MS;
import static com.projectt48.T9.service.CloudflareHttpClient.UPDATE_TIMEOUT_MS;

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
        /** Cloudflare n'a pas répondu, et la zone ne se lit plus : la demande a pu aboutir quand même. */
        NO_ANSWER,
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

    /**
     * Les réponses de Cloudflare à une demande faite en plusieurs écritures.
     *
     * <p>Une coupure levait, et ce qui avait déjà été accepté était oublié : l'enregistrement existait chez
     * Cloudflare, T9 ne le connaissait pas, et un nouvel essai répondait « nom déjà pris ».
     */
    private static final class Answers {
        private final List<String> problems = new ArrayList<>();
        private boolean accepted;
        /** Cloudflare ne répond plus : le reste n'est plus demandé, chaque attente dure plusieurs secondes. */
        private boolean silent;
        private boolean interrupted;

        /**
         * @param afterCut la réponse perdue, ce qui empêche l'écriture d'être faite — vide si elle l'est ; il lève
         *                 s'il n'en sait rien
         * @return vrai si l'écriture est faite
         */
        private boolean ask(String type, Callable<Optional<Refusal>> write, Callable<Optional<String>> afterCut) throws Exception {
            if (silent) {
                problems.add(type + " : non demandé");
                return false;
            }
            try {
                final Optional<Refusal> refusal = write.call();
                refusal.ifPresent(refused -> problems.add(type + " : " + refused.reason()));
                accepted |= refusal.isEmpty();
                return refusal.isEmpty();
            } catch (InterruptedException stopped) {
                interrupted = true;
            } catch (IOException cut) {
                try {
                    final Optional<String> problem = afterCut.call();
                    problem.ifPresent(reason -> problems.add(type + " : " + reason));
                    accepted |= problem.isEmpty();
                    return problem.isEmpty();
                } catch (InterruptedException stopped) {
                    interrupted = true;
                } catch (IOException | RuntimeException stillCut) {
                    // la demande a pu aboutir : la personne en est prévenue
                }
            }
            silent = true;
            problems.add(type + " : aucune réponse");
            return false;
        }

        /** À appeler une fois tout enregistré : H2 fermerait la base sous un fil interrompu. */
        private Result result(String name) {
            if (interrupted) Thread.currentThread().interrupt();
            if (problems.isEmpty()) return Result.of(Outcome.DONE, name);
            return new Result(accepted ? Outcome.PARTIAL : silent ? Outcome.NO_ANSWER : Outcome.REFUSED, name, String.join(" ; ", problems));
        }
    }

    private interface Write {
        Result in(CloudflareConf conf) throws Exception;
    }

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
            final Map<IpSupport, String> addresses = new EnumMap<>(IpSupport.class);
            final Optional<Result> unknown = findAddresses(idUser, name, families(families), addresses);
            if (unknown.isPresent()) return unknown.get();
            final Answers answers = createRecords(conf, entry, addresses);
            if (!entry.getRecordTypeList().isEmpty()) follow(idUser, idConf, zone, entry);
            return answers.result(name);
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
            final Map<IpSupport, String> addresses = new EnumMap<>(IpSupport.class);
            final Optional<Result> unknown = findAddresses(idUser, name, missing, addresses);
            return unknown.isPresent() ? unknown.get() : createRecords(conf, entry, addresses).result(name);
        });
    }

    /** @return ce qui arrête tout avant le premier enregistrement : une adresse introuvable ; vide sinon */
    private static Optional<Result> findAddresses(String idUser, String name, List<IpSupport> families, Map<IpSupport, String> found) {
        for (IpSupport family : families) {
            final String address = ServiceUtil.publicAddress.apply(idUser, family == IpSupport.IPV4);
            if (address == null || address.isEmpty()) {
                return Optional.of(new Result(Outcome.NO_ADDRESS, name, family == IpSupport.IPV4 ? "IPv4" : "IPv6"));
            }
            found.put(family, address);
        }
        return Optional.empty();
    }

    /** Ajoute à l'entrée les enregistrements que Cloudflare a créés, y compris quand sa réponse s'est perdue. */
    private static Answers createRecords(CloudflareConf conf, DnsEntry entry, Map<IpSupport, String> addresses) throws Exception {
        final Answers answers = new Answers();
        final String name = entry.getSubDomainName();
        for (Map.Entry<IpSupport, String> wanted : addresses.entrySet()) {
            final String type = type(wanted.getKey());
            final String address = wanted.getValue();
            final boolean created = answers.ask(type,
                    () -> CloudflareHttpClient.createRecord(conf, type, name, address, entry.getTtl(), entry.isProxied()),
                    () -> CloudflareHttpClient.recordsNamed(conf, name, UPDATE_TIMEOUT_MS).stream()
                            .anyMatch(record -> type.equals(record.type()) && CloudflareHttpClient.sameAddress(address, record.content()))
                            ? Optional.empty() : Optional.of("aucune réponse, rien n'a été créé"));
            if (created) entry.addRecordType(new RecordType(type, address));
        }
        return answers;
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

            final Answers answers = new Answers();
            for (ZoneRecord record : records) {
                // régler deux fois ne change rien : la réponse perdue se redemande
                final Callable<Optional<Refusal>> setting = () -> CloudflareHttpClient.changeRecord(conf, record.id(), ttl, proxied);
                answers.ask(record.type(), setting, () -> setting.call().map(Refusal::reason));
            }
            final Result result = answers.result(name);
            if (result.outcome() != Outcome.DONE) return result;
            entry.setTtl(proxied ? 0 : ttl);
            entry.setProxied(proxied);
            repository.saveSettings(idUser, idConf, entry);
            return result;
        });
    }

    // ----------------------------------------------------------------

    private static Result write(String idUser, String idConf, String name, Write write) {
        return UpdateService.getInstanceUpdateService().whileIdle(idUser, idConf, () -> {
            // lus ici : un compte effacé juste avant n'écrit plus rien
            if (ServiceUserService.getUserStatus(idUser) != UserServiceStatus.userEnabled) return Result.of(Outcome.ACCOUNT_INACTIVE, name);
            final CloudflareConf conf = new CloudflareConfigService().getConfiguration(idUser, idConf);
            if (conf == null) return Result.of(Outcome.NOT_FOUND, name);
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
