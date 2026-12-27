package com.projectt48.T9.service;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.interfaces.OpenZone;
import com.projectt48.T9.model.CloudflareConf;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.DnsUpdateResult;
import com.projectt48.T9.records.PublicAddress;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.service.CloudflareHttpClient.Refusal;
import com.projectt48.T9.service.CloudflareHttpClient.RefusedException;
import com.projectt48.T9.service.CloudflareHttpClient.ZoneRecord;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.projectt48.T9.service.CloudflareHttpClient.UPDATE_TIMEOUT_MS;
import static com.projectt48.T9.service.CloudflareHttpClient.sameAddress;

/**
 * Une zone Cloudflare pendant sa mise à jour.
 *
 * <p>Chaque entrée faisait sa propre lecture : vingt entrées, vingt appels, et autant d'attentes à la suite
 * quand Cloudflare ne répondait pas, pendant lesquelles les autres comptes n'avançaient plus. La zone se lit en
 * une fois, et après une première panne plus rien n'est demandé : les entrées qui avaient encore besoin de
 * Cloudflare échouent aussitôt, avec la même raison.
 */
final class CloudflareZone implements OpenZone {

    private final CloudflareConf conf;
    private final boolean createMissing;
    private final PublicAddresses addresses;
    private Map<String, List<ZoneRecord>> byName;
    private Exception failure;

    CloudflareZone(CloudflareConf conf, boolean createMissing, PublicAddresses addresses) {
        this.conf = conf;
        this.createMissing = createMissing;
        this.addresses = addresses;
    }

    /**
     * Aligne les enregistrements A et AAAA d'une entrée sur les adresses publiques courantes.
     *
     * <p>Un refus de Cloudflare (403 jeton révoqué, 429 quota, 400 contenu refusé) ou une adresse publique
     * introuvable pour un type que l'entrée doit maintenir sont des échecs. Un nom absent de la zone, ou qui
     * n'y a plus aucun enregistrement du type suivi — remplacé par un CNAME, par exemple —, est une
     * désynchronisation : rien n'y est à jour, et l'entrée passait pour l'être.
     *
     * <p>Quand un nom a plusieurs adresses du même type — un serveur par adresse —, une seule est à cette
     * machine ({@link #ours}). Elles étaient toutes remplacées : celle de l'autre serveur était perdue, et
     * Cloudflare refusait ensuite le doublon à chaque cycle.
     */
    @Override
    public DnsUpdateResult update(DnsEntry entry) throws Exception {
        final List<ZoneRecord> named;
        try {
            named = recordsOf(entry.getSubDomainName());
        } catch (RefusedException refused) {
            return DnsUpdateResult.failed("lecture de la zone refusée : HTTP " + refused.status(), refused.isPassing());
        }
        if (named.isEmpty()) {
            return DnsUpdateResult.desynchronized(entry.getSubDomainName() + " n'existe plus chez Cloudflare : recréez l'entrée ou retirez-la du suivi");
        }

        final Map<String, List<ZoneRecord>> byType = named.stream()
                .filter(record -> "A".equals(record.type()) || "AAAA".equals(record.type()))
                .collect(Collectors.groupingBy(ZoneRecord::type, LinkedHashMap::new, Collectors.toList()));
        final Report report = new Report();
        boolean followedFound = false;
        for (Map.Entry<String, List<ZoneRecord>> family : byType.entrySet()) {
            final String type = family.getKey();
            ZoneRecord changed = null;
            String address = null;
            if (follows(entry, type)) {
                followedFound = true;
                address = addressFor(type, report);
                if (address != null) changed = align(type, family.getValue(), address, report);
            }
            for (ZoneRecord record : family.getValue()) report.records.add(new RecordType(type, record == changed ? address : record.content()));
        }

        if (createMissing) {
            // un enregistrement ajouté sans proxy à côté d'un autre qui en a un dévoilerait l'adresse cachée
            boolean proxied = entry.isProxied();
            for (List<ZoneRecord> records : byType.values()) {
                for (ZoneRecord record : records) if (record.proxied() != null) proxied = record.proxied();
            }
            for (String type : List.of("AAAA", "A")) {
                if (follows(entry, type) && !byType.containsKey(type)) create(type, entry, proxied, report);
            }
        }
        return report.result(followedFound, entry.getSubDomainName());
    }

    /** @return l'enregistrement qui porte désormais cette adresse ; {@code null} si rien n'a changé */
    private ZoneRecord align(String type, List<ZoneRecord> sameType, String address, Report report) throws Exception {
        final Optional<ZoneRecord> ours = ours(sameType, address);
        if (ours.isEmpty()) {
            report.problem(type + " : ce nom a " + sameType.size() + " adresses, et aucune n'est connue comme celle de cette machine. "
                    + "Mettez " + address + " dans la sienne chez Cloudflare : T9 la suivra ensuite sans toucher aux autres", false);
            return null;
        }
        if (sameAddress(address, ours.get().content())) return null;
        final Optional<Refusal> refusal = reach(() -> CloudflareHttpClient.changeAddress(conf, ours.get().id(), address));
        if (refusal.isPresent()) {
            report.problem(type + " : mise à jour refusée, " + refusal.get().reason(), refusal.get().passing());
            return null;
        }
        report.done.add(type + " → " + address);
        return ours.get();
    }

    private void create(String type, DnsEntry entry, boolean proxied, Report report) throws Exception {
        final String address = addressFor(type, report);
        if (address == null) return;
        final Optional<Refusal> refusal = reach(() ->
                CloudflareHttpClient.createRecord(conf, type, entry.getSubDomainName(), address, entry.getTtl(), proxied));
        if (refusal.isPresent()) {
            report.problem("création " + type + " refusée : " + refusal.get().reason(), refusal.get().passing());
        } else {
            report.done.add(type + " créé → " + address);
            report.records.add(new RecordType(type, address));
        }
    }

    /**
     * L'enregistrement de cette machine parmi ceux d'un nom et d'un type : le seul, celui qui a déjà la bonne
     * adresse, ou celui qui porte la plus récente des adresses que la machine a eues.
     *
     * @return vide si rien ne dit lequel est le sien ; les autres mènent à d'autres serveurs
     */
    private static Optional<ZoneRecord> ours(List<ZoneRecord> sameType, String current) {
        if (sameType.size() == 1) return Optional.of(sameType.getFirst());
        return Stream.concat(Stream.of(current), HistoryService.addresses().stream().map(PublicAddress::address))
                .flatMap(address -> sameType.stream().filter(record -> sameAddress(address, record.content())))
                .findFirst();
    }

    // ---------------------------------------------------------------- la zone et les adresses

    private List<ZoneRecord> recordsOf(String name) throws Exception {
        if (byName == null) {
            byName = reach(() -> CloudflareHttpClient.zoneRecords(conf, UPDATE_TIMEOUT_MS)).stream()
                    .collect(Collectors.groupingBy(record -> record.name().toLowerCase(Locale.ROOT)));
        }
        return byName.getOrDefault(name.toLowerCase(Locale.ROOT), List.of());
    }

    /** Un appel à Cloudflare, sauf si le précédent n'a pas abouti. */
    private <T> T reach(Callable<T> call) throws Exception {
        if (failure != null) throw failure;
        try {
            return call.call();
        } catch (InterruptedException cut) {
            throw cut;
        } catch (Exception e) {
            failure = e;
            throw e;
        }
    }

    /** @return {@code null} si elle est introuvable ; le compte rendu le dit */
    private String addressFor(String type, Report report) throws InterruptedException {
        final boolean ipv4 = "A".equals(type);
        final String address = addresses.find(ipv4).orElse(null);
        if (address == null) report.problem(type + " : adresse " + (ipv4 ? "IPv4" : "IPv6") + " publique introuvable", true);
        return address;
    }

    private static boolean follows(DnsEntry entry, String type) {
        return CloudflareHttpClient.supports(entry.getIpSupport(), "A".equals(type) ? IpSupport.IPV4 : IpSupport.IPV6);
    }

    /** Ce qui a été fait d'une entrée, et ce qui l'a empêché. */
    private static final class Report {
        private final List<RecordType> records = new ArrayList<>();
        private final List<String> done = new ArrayList<>();
        private final List<String> problems = new ArrayList<>();
        /** L'un des problèmes peut finir de lui-même. */
        private boolean passing;

        private void problem(String reason, boolean passing) {
            problems.add(reason);
            this.passing |= passing;
        }

        private DnsUpdateResult result(boolean followedFound, String name) {
            final List<RecordType> now = records.stream().distinct().toList();
            if (!problems.isEmpty()) {
                return DnsUpdateResult.failed(String.join(" ; ", problems) + (done.isEmpty() ? "" : " (" + String.join(", ", done) + ")"),
                        now, !done.isEmpty(), passing);
            }
            if (!done.isEmpty()) return DnsUpdateResult.updated(String.join(", ", done), now);
            return followedFound ? DnsUpdateResult.unchanged(now)
                    : DnsUpdateResult.desynchronized(name + " n'a plus d'enregistrement du type suivi chez Cloudflare : recréez l'entrée ou retirez-la du suivi");
        }
    }
}
