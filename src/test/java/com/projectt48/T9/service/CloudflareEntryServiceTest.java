package com.projectt48.T9.service;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.service.CloudflareConfigService.Zone;
import com.projectt48.T9.service.CloudflareEntryService.Outcome;
import com.projectt48.T9.service.CloudflareEntryService.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Créer, recréer et régler une entrée chez un faux Cloudflare — et ne jamais toucher à celles d'un autre compte. */
class CloudflareEntryServiceTest {

    private static final String USER = "alice";
    private static final String OTHER = "bob";
    private static final String V4 = "203.0.113.5";
    private static final String V6 = "2001:db8::5";

    private final CloudflareConfigService service = new CloudflareConfigService();
    private final BiFunction<String, Boolean, String> realLookup = ServiceUtil.publicAddress;
    private FakeCloudflare cloudflare;

    @BeforeEach
    void anActiveAccountAndAKnownAddress() throws Exception {
        cloudflare = new FakeCloudflare(USER, OTHER);
        ServiceUtil.publicAddress = (idUser, ipv4) -> ipv4 ? V4 : V6;
        ServiceUserService.removeManualDisable(USER);
        ServiceUserService.removeManualDisable(OTHER);
    }

    @AfterEach
    void backToTheRealWorld() {
        ServiceUtil.publicAddress = realLookup;
        cloudflare.close();
    }

    // ---------------------------------------------------------------- créer

    @Test
    void aCreatedEntryIsInTheZoneFollowedAndInTheHistory() {
        final String idConf = added();

        assertEquals(new Result(Outcome.DONE, "vpn.exemple.test", ""),
                CloudflareEntryService.create(USER, idConf, " VPN ", IpSupport.IPV4_AND_IPV6, 300, false));

        assertEquals(List.of("POST A vpn.exemple.test " + V4 + " 300 false", "POST AAAA vpn.exemple.test " + V6 + " 300 false"), cloudflare.writes);
        final DnsEntry vpn = entry(USER, idConf, "vpn.exemple.test");
        assertTrue(vpn.isDomainVerified());
        assertEquals(SyncState.SYNCED, vpn.getInternalData().getSyncState());
        assertEquals(300, vpn.getTtl());
        assertEquals(List.of(new RecordType("A", V4), new RecordType("AAAA", V6)), vpn.getRecordTypeList());
        assertEquals(List.of("vpn.exemple.test SYNCED A créé → " + V4 + ", AAAA créé → " + V6), HistoryService.changes(USER, 10).stream()
                .map((EntryChange change) -> change.name() + " " + change.state() + " " + change.detail()).toList());
    }

    @Test
    void behindTheProxyTheTtlIsAutomatic() {
        final String idConf = added();

        CloudflareEntryService.create(USER, idConf, "", IpSupport.IPV4, 3600, true);

        assertEquals(List.of("POST A exemple.test " + V4 + " 1 true"), cloudflare.writes);
        assertTrue(entry(USER, idConf, "exemple.test").isProxied());
    }

    @Test
    void aNameAlreadyUsedIsLeftAlone() {
        cloudflare.zone.addAll(List.of("A www.exemple.test 198.51.100.9", "CNAME blog.exemple.test ailleurs.test", "TXT note.exemple.test texte"));
        final String idConf = added();

        assertEquals(Outcome.NAME_TAKEN, create(idConf, "www", IpSupport.IPV4).outcome());
        assertEquals(Outcome.NAME_TAKEN, create(idConf, "blog", IpSupport.IPV4).outcome());
        assertEquals(Outcome.INVALID_NAME, create(idConf, "deux mots", IpSupport.IPV4).outcome());
        assertEquals(List.of(), cloudflare.writes);
        assertEquals(Outcome.DONE, create(idConf, "note", IpSupport.IPV4).outcome(), "un TXT n'empêche rien");
    }

    @Test
    void aMissingAddressCreatesNothing() {
        final String idConf = added();
        ServiceUtil.publicAddress = (idUser, ipv4) -> ipv4 ? V4 : null;

        assertEquals(new Result(Outcome.NO_ADDRESS, "vpn.exemple.test", "IPv6"), create(idConf, "vpn", IpSupport.IPV4_AND_IPV6));

        assertEquals(List.of(), cloudflare.writes);
        assertNull(entry(USER, idConf, "vpn.exemple.test"));
    }

    @Test
    void aRefusalSaysWhyAndKeepsOnlyWhatWasAccepted() {
        final String idConf = added();
        cloudflare.refused = write -> write.startsWith("POST AAAA");

        final Result partial = create(idConf, "vpn", IpSupport.IPV4_AND_IPV6);

        assertEquals(new Result(Outcome.PARTIAL, "vpn.exemple.test", "AAAA : HTTP 400 — refus de test"), partial);
        assertEquals(IpSupport.IPV4, entry(USER, idConf, "vpn.exemple.test").getIpSupport(), "l'IPv6 refusée n'est pas suivie");

        cloudflare.refused = write -> true;
        assertEquals(Outcome.REFUSED, create(idConf, "mail", IpSupport.IPV4).outcome());
        assertNull(entry(USER, idConf, "mail.exemple.test"));
    }

    @Test
    void aDomainWithoutAnyEntryLeftKeepsItsNameAndTakesANewOne() {
        cloudflare.zone.add("A www.exemple.test " + V4);
        final String idConf = added();
        DnsConfigurationService.removeConfigurationDNS(USER, idConf, entry(USER, idConf, "www.exemple.test").getIdSubDomain());

        assertEquals("exemple.test", DnsConfigurationService.getAllConfigurationDNS(USER, idConf).getNameDomain());
        assertEquals(Outcome.DONE, create(idConf, "vpn", IpSupport.IPV4).outcome());
        assertEquals(1, DnsConfigurationService.getAllConfigurationDNS(USER, idConf).getDnsList().size());
    }

    // ---------------------------------------------------------------- créer, le réseau coupé

    @Test
    void aCutKeepsWhatWasAlreadyAccepted() {
        final String idConf = added();
        cloudflare.lostRequests.add("POST AAAA");
        cloudflare.outageAfterLoss = 503;

        assertEquals(new Result(Outcome.PARTIAL, "vpn.exemple.test", "AAAA : aucune réponse"), create(idConf, "vpn", IpSupport.IPV4_AND_IPV6));

        final DnsEntry vpn = entry(USER, idConf, "vpn.exemple.test");
        assertTrue(vpn.isDomainVerified());
        assertEquals(IpSupport.IPV4, vpn.getIpSupport());
        assertEquals(List.of(new RecordType("A", V4)), vpn.getRecordTypeList());
        assertEquals(List.of("A créé → " + V4), HistoryService.changes(USER, 10).stream().map(EntryChange::detail).toList());
    }

    @Test
    void aLostAnswerIsReadBackFromTheZone() {
        final String idConf = added();
        cloudflare.lostAnswers.add("POST A");

        assertEquals(new Result(Outcome.DONE, "vpn.exemple.test", ""), create(idConf, "vpn", IpSupport.IPV4_AND_IPV6));

        assertEquals(List.of("POST A vpn.exemple.test " + V4 + " 1 false", "POST AAAA vpn.exemple.test " + V6 + " 1 false"), cloudflare.writes);
        assertEquals(List.of(new RecordType("A", V4), new RecordType("AAAA", V6)), entry(USER, idConf, "vpn.exemple.test").getRecordTypeList());
    }

    @Test
    void aCutBeforeAnythingFollowsNothingAndAsksForNothingMore() {
        final String idConf = added();
        cloudflare.lostRequests.add("POST A");
        cloudflare.outageAfterLoss = 503;

        assertEquals(new Result(Outcome.NO_ANSWER, "vpn.exemple.test", "A : aucune réponse ; AAAA : non demandé"),
                create(idConf, "vpn", IpSupport.IPV4_AND_IPV6));

        assertEquals(1, cloudflare.attempts.get());
        assertNull(entry(USER, idConf, "vpn.exemple.test"));
        assertEquals(List.of(), HistoryService.changes(USER, 10));

        cloudflare.outage = 0;
        cloudflare.lostRequests.add("POST A");
        cloudflare.outageAfterLoss = 0;
        assertEquals(new Result(Outcome.REFUSED, "vpn.exemple.test", "A : aucune réponse, rien n'a été créé"), create(idConf, "vpn", IpSupport.IPV4));
        assertEquals(Outcome.DONE, create(idConf, "vpn", IpSupport.IPV4).outcome(), "un nouvel essai passe");
    }

    // ---------------------------------------------------------------- recréer

    @Test
    void anEntryGoneFromTheZoneComesBackWithItsSettings() {
        cloudflare.zone.add("A www.exemple.test 198.51.100.9 1 true");
        final String idConf = added();
        cloudflare.zone.clear();

        assertEquals(Outcome.DONE, CloudflareEntryService.recreate(USER, idConf, entry(USER, idConf, "www.exemple.test")).outcome());

        assertEquals(List.of("POST A www.exemple.test " + V4 + " 1 true"), cloudflare.writes);
        assertEquals(Outcome.NAME_TAKEN, CloudflareEntryService.recreate(USER, idConf, entry(USER, idConf, "www.exemple.test")).outcome());
        cloudflare.zone.set(0, "CNAME www.exemple.test ailleurs.test");
        assertEquals(Outcome.NAME_TAKEN, CloudflareEntryService.recreate(USER, idConf, entry(USER, idConf, "www.exemple.test")).outcome());
    }

    // ---------------------------------------------------------------- régler

    @Test
    void theSettingsReachEveryAddressOfTheNameAndNothingElse() {
        cloudflare.zone.addAll(List.of("A www.exemple.test " + V4, "AAAA www.exemple.test " + V6, "A vpn.exemple.test " + V4));
        final String idConf = added();
        final DnsEntry www = entry(USER, idConf, "www.exemple.test");

        assertEquals(Outcome.DONE, CloudflareEntryService.change(USER, idConf, www, 600, false).outcome());
        assertEquals(600, entry(USER, idConf, "www.exemple.test").getTtl());
        assertEquals(Outcome.DONE, CloudflareEntryService.change(USER, idConf, www, 600, true).outcome());

        assertEquals(List.of("PATCH A 600 false", "PATCH AAAA 600 false", "PATCH A 1 true", "PATCH AAAA 1 true"), cloudflare.writes);
        assertTrue(entry(USER, idConf, "www.exemple.test").isProxied());
        assertEquals(0, entry(USER, idConf, "www.exemple.test").getTtl());
        assertEquals("A vpn.exemple.test " + V4, cloudflare.zone.getLast());

        cloudflare.zone.clear();
        assertEquals(Outcome.NOT_IN_ZONE, CloudflareEntryService.change(USER, idConf, www, 600, false).outcome());
        assertTrue(entry(USER, idConf, "www.exemple.test").isProxied(), "rien n'a changé chez Cloudflare, ni ici");
    }

    @Test
    void aSettingWhoseAnswerIsLostIsAskedAgain() {
        cloudflare.zone.addAll(List.of("A www.exemple.test " + V4, "AAAA www.exemple.test " + V6));
        final String idConf = added();
        cloudflare.lostAnswers.add("PATCH A");

        assertEquals(Outcome.DONE, CloudflareEntryService.change(USER, idConf, entry(USER, idConf, "www.exemple.test"), 600, false).outcome());

        assertEquals(List.of("PATCH A 600 false", "PATCH A 600 false", "PATCH AAAA 600 false"), cloudflare.writes);
        assertEquals(600, entry(USER, idConf, "www.exemple.test").getTtl());

        cloudflare.lostRequests.add("PATCH AAAA");
        cloudflare.outageAfterLoss = 503;
        assertEquals(new Result(Outcome.PARTIAL, "www.exemple.test", "AAAA : HTTP 503"),
                CloudflareEntryService.change(USER, idConf, entry(USER, idConf, "www.exemple.test"), 120, false));
        assertEquals(600, entry(USER, idConf, "www.exemple.test").getTtl(), "un réglage à moitié passé n'est pas annoncé comme fait");
    }

    @Test
    void theEngineDoesNotRevealAnAddressTheProxyHides() {
        cloudflare.zone.add("A www.exemple.test " + V4 + " 1 true");
        final String idConf = added();
        final DnsEntry www = entry(USER, idConf, "www.exemple.test");
        www.setIpSupport(IpSupport.IPV4_AND_IPV6);
        // T9 croit l'entrée sans proxy : la zone fait foi
        www.setProxied(false);
        final Setting createMissing = new Setting();
        createMissing.setPermitCreateEntry(true);

        InstantUpdate.syncEntry(www, InstantUpdate.openZone(RegisterNormalised.CloudFlare, createMissing, USER, idConf, new PublicAddresses(USER)),
                USER, idConf, changed -> {
                });

        assertEquals(List.of("POST AAAA www.exemple.test " + V6 + " 1 true"), cloudflare.writes);
    }

    // ---------------------------------------------------------------- chacun chez soi

    @Test
    void anotherAccountCanNeitherReadNorWrite() {
        cloudflare.zone.add("A www.exemple.test " + V4);
        final String idConf = added();
        final DnsEntry www = entry(USER, idConf, "www.exemple.test");

        assertEquals(Outcome.NOT_FOUND, CloudflareEntryService.create(OTHER, idConf, "vpn", IpSupport.IPV4, 0, false).outcome());
        assertEquals(Outcome.NOT_FOUND, CloudflareEntryService.change(OTHER, idConf, www, 600, true).outcome());
        assertEquals(Outcome.NOT_FOUND, CloudflareEntryService.recreate(OTHER, idConf, www).outcome());
        assertEquals(CloudflareConfigService.Outcome.NOT_FOUND, service.reload(OTHER, idConf).outcome());
        DnsConfigurationService.removeConfigurationDNS(OTHER, idConf, www.getIdSubDomain());
        new RegisterNormalisedService<>(RegisterNormalised.CloudFlare).removeConfigurationConf(OTHER, idConf);

        assertEquals(List.of(), cloudflare.writes);
        assertEquals(List.of(), DnsConfigurationService.getAllIdConf(OTHER));
        assertEquals(List.of(), DnsConfigurationService.getAllConfigurationDNS(OTHER, idConf).getDnsList());
        assertEquals("", DnsConfigurationService.getAllConfigurationDNS(OTHER, idConf).getNameDomain());
        assertNull(service.getConfiguration(OTHER, idConf), "le jeton d'un autre");
        assertEquals(1, DnsConfigurationService.getAllConfigurationDNS(USER, idConf).getDnsList().size());
        create(idConf, "vpn", IpSupport.IPV4);
        assertEquals(1, HistoryService.changes(USER, 10).size());
        assertEquals(List.of(), HistoryService.changes(OTHER, 10));
    }

    @Test
    void aSuspendedAccountWritesNothing() {
        cloudflare.zone.add("A www.exemple.test " + V4);
        final String idConf = added();
        ServiceUserService.addManualDisable(USER);

        assertEquals(Outcome.ACCOUNT_INACTIVE, create(idConf, "vpn", IpSupport.IPV4).outcome());
        assertEquals(Outcome.ACCOUNT_INACTIVE, CloudflareEntryService.change(USER, idConf, entry(USER, idConf, "www.exemple.test"), 600, true).outcome());
        assertEquals(List.of(), cloudflare.writes);
    }

    @Test
    void nothingIsWrittenWhileTheDomainIsBeingUpdated() {
        final String idConf = added();

        final Optional<Outcome> during = UpdateService.getInstanceUpdateService().whileIdle(USER, idConf, () -> create(idConf, "vpn", IpSupport.IPV4).outcome());

        assertEquals(Optional.of(Outcome.BUSY), during);
        assertEquals(List.of(), cloudflare.writes);
        assertFalse(UpdateService.getInstanceUpdateService().whileIdle(USER, idConf, () -> "libre").isEmpty());
    }

    // ----------------------------------------------------------------

    /** La zone du faux Cloudflare, ajoutée au compte de test, toutes ses entrées suivies. */
    private String added() {
        final Zone read = service.read(USER, "zone1", FakeCloudflare.TOKEN);
        read.records().getDnsList().forEach(entry -> entry.setDomainVerified(true));
        return service.create(USER, read).idConf();
    }

    private static Result create(String idConf, String name, IpSupport families) {
        return CloudflareEntryService.create(USER, idConf, name, families, 0, false);
    }

    private static DnsEntry entry(String idUser, String idConf, String name) {
        return DnsConfigurationService.getAllConfigurationDNS(idUser, idConf).getDnsList().stream()
                .filter(entry -> name.equals(entry.getSubDomainName())).findFirst().orElse(null);
    }
}
