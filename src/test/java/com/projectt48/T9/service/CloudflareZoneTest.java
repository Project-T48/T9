package com.projectt48.T9.service;

import com.projectt48.T9.db.DnsListDataBase;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.records.ZoneChanges;
import com.projectt48.T9.service.CloudflareConfigService.Outcome;
import com.projectt48.T9.service.CloudflareConfigService.Zone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lire, ajouter, recharger et mettre à jour une zone, contre un faux Cloudflare local et la base de test. */
class CloudflareZoneTest {

    private static final String USER = "alice";
    private static final String TOKEN = FakeCloudflare.TOKEN;
    private static final String HOME = "203.0.113.5";
    private static final String NEW_HOME = "203.0.113.77";
    private static final String ELSEWHERE = "198.51.100.9";

    private final CloudflareConfigService cloudflare = new CloudflareConfigService();
    private final BiFunction<String, Boolean, String> realLookup = ServiceUtil.publicAddress;
    private FakeCloudflare fake;
    private List<String> zone;
    private List<String> writes;

    @BeforeEach
    void emptyDataBaseAndFakeCloudflare() throws Exception {
        fake = new FakeCloudflare(USER);
        ServiceUtil.publicAddress = (idUser, ipv4) -> ipv4 ? NEW_HOME : null;
        zone = fake.zone;
        writes = fake.writes;
    }

    @AfterEach
    void backToCloudflare() {
        ServiceUtil.publicAddress = realLookup;
        fake.close();
    }

    // ---------------------------------------------------------------- lire et ajouter

    @Test
    void readingAZoneProposesOnlyWhatLeadsHereAndSavesNothing() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A mail.exemple.test " + ELSEWHERE, "MX exemple.test mail"));
        HistoryService.addressSeen(true, HOME);
        HistoryService.addressSeen(true, NEW_HOME);

        final Zone read = cloudflare.read(USER, " zone1 ", TOKEN);

        assertEquals(Outcome.READ, read.outcome());
        assertEquals("exemple.test", read.records().getNameDomain());
        assertEquals(List.of("www.exemple.test true", "mail.exemple.test false"), read.records().getDnsList().stream()
                .map(entry -> entry.getSubDomainName() + " " + entry.isDomainVerified()).toList());
        assertEquals(List.of(), DnsConfigurationService.getAllIdConf(USER));
        assertEquals(Outcome.INVALID_CREDENTIALS, cloudflare.read(USER, "zone1", "un autre").outcome());
        assertEquals(Outcome.INVALID_CREDENTIALS, cloudflare.read(USER, "x/../zone1", TOKEN).outcome(), "l'identifiant entre dans l'adresse");
    }

    @Test
    void aNameSharedWithAnotherServerIsNotProposed() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A www.exemple.test " + ELSEWHERE,
                "A both.exemple.test " + HOME, "AAAA both.exemple.test 2001:db8::1"));
        HistoryService.addressSeen(true, HOME);

        assertEquals(List.of("www.exemple.test false", "both.exemple.test true"),
                cloudflare.read(USER, "zone1", TOKEN).records().getDnsList().stream()
                        .map(entry -> entry.getSubDomainName() + " " + entry.isDomainVerified()).toList());
    }

    @Test
    void aZoneIsAddedOnceWithTheChoicesMade() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A mail.exemple.test " + ELSEWHERE));
        final Zone read = cloudflare.read(USER, "zone1", TOKEN);
        read.records().getDnsList().getLast().setDomainVerified(true);

        final CloudflareConfigService.Result result = cloudflare.create(USER, read);

        assertEquals(Outcome.CREATED, result.outcome());
        assertFalse(entry(result.idConf(), "www.exemple.test").isDomainVerified());
        assertTrue(entry(result.idConf(), "mail.exemple.test").isDomainVerified());
        assertEquals(Outcome.ALREADY_EXISTS, cloudflare.create(USER, read).outcome());
        assertEquals(Outcome.ALREADY_EXISTS, cloudflare.read(USER, "zone1", TOKEN).outcome());
    }

    // ---------------------------------------------------------------- recharger

    @Test
    void reloadingKeepsTheChoicesAndFollowsNothingNew() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A off.exemple.test " + HOME, "A gone.exemple.test " + HOME));
        final String idConf = added();
        follow(idConf, "off.exemple.test", false);
        final String idWww = entry(idConf, "www.exemple.test").getIdSubDomain();
        zone.removeLast();
        zone.add("A new.exemple.test " + ELSEWHERE);

        final CloudflareConfigService.Result result = cloudflare.reload(USER, idConf);

        assertEquals(new ZoneChanges(List.of("new.exemple.test"), List.of("gone.exemple.test"), List.of(), List.of()), result.changes());
        assertEquals(idWww, entry(idConf, "www.exemple.test").getIdSubDomain());
        assertTrue(entry(idConf, "www.exemple.test").isDomainVerified());
        assertFalse(entry(idConf, "off.exemple.test").isDomainVerified());
        assertFalse(entry(idConf, "new.exemple.test").isDomainVerified());
        assertEquals(SyncState.SKIPPED, entry(idConf, "new.exemple.test").getInternalData().getSyncState());
        assertNull(entry(idConf, "gone.exemple.test"));
        assertTrue(cloudflare.reload(USER, idConf).changes().isEmpty());
        assertEquals(List.of(), writes);
        assertEquals(Outcome.NOT_FOUND, cloudflare.reload(USER, "inconnue").outcome());
    }

    @Test
    void anEntryThatOnlyHasTheOtherAddressLeftIsNoLongerFollowed() {
        zone.addAll(List.of("A www.exemple.test " + ELSEWHERE, "AAAA www.exemple.test 2001:db8::1"));
        final String idConf = added();
        final DnsEntry www = entry(idConf, "www.exemple.test");
        www.setIpSupport(IpSupport.IPV6);
        DnsConfigurationService.addConfigurationDNS(USER, idConf, www);
        zone.removeLast();

        assertEquals(List.of("www.exemple.test"), cloudflare.reload(USER, idConf).changes().unfollowed());
        assertFalse(entry(idConf, "www.exemple.test").isDomainVerified());
    }

    @Test
    void thePreferenceOfTheAccountOnlyAppliesToNewEntries() {
        zone.addAll(List.of("AAAA six.exemple.test 2001:db8::6", "A both.exemple.test " + HOME, "AAAA both.exemple.test 2001:db8::1"));
        final String idConf = added();
        SettingService.updateSetting(USER, setting -> setting.setIpTypeVerify(IpSupport.IPV4));

        assertTrue(cloudflare.reload(USER, idConf).changes().isEmpty(), "rien n'a bougé dans la zone");

        assertTrue(entry(idConf, "six.exemple.test").isDomainVerified());
        assertEquals(IpSupport.IPV6, entry(idConf, "six.exemple.test").getIpSupport());
        assertEquals(IpSupport.IPV4_AND_IPV6, entry(idConf, "both.exemple.test").getIpSupport());

        zone.addAll(List.of("AAAA newsix.exemple.test 2001:db8::7", "A newboth.exemple.test " + HOME, "AAAA newboth.exemple.test 2001:db8::1"));
        assertEquals(new ZoneChanges(List.of("newboth.exemple.test"), List.of(), List.of(), List.of()), cloudflare.reload(USER, idConf).changes());
        assertNull(entry(idConf, "newsix.exemple.test"));
        assertEquals(IpSupport.IPV4, entry(idConf, "newboth.exemple.test").getIpSupport());
        assertEquals(List.of(new RecordType("A", HOME)), entry(idConf, "newboth.exemple.test").getRecordTypeList());
    }

    @Test
    void anEntryThatLosesOneOfItsTwoAddressesIsInTheSummary() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A off.exemple.test " + HOME,
                "AAAA www.exemple.test 2001:db8::1", "AAAA off.exemple.test 2001:db8::1"));
        final String idConf = added();
        follow(idConf, "off.exemple.test", false);
        zone.removeLast();
        zone.removeLast();

        assertEquals(new ZoneChanges(List.of(), List.of(), List.of("www.exemple.test"), List.of()), cloudflare.reload(USER, idConf).changes());

        assertTrue(entry(idConf, "www.exemple.test").isDomainVerified());
        assertEquals(IpSupport.IPV4, entry(idConf, "www.exemple.test").getIpSupport());
        assertTrue(cloudflare.reload(USER, idConf).changes().isEmpty(), "une seule fois");
    }

    @Test
    void anEntryBackInTheZoneIsNoLongerMissing() {
        zone.add("A www.exemple.test " + HOME);
        final String idConf = added();
        zone.clear();
        update(idConf, "www.exemple.test");
        assertEquals(SyncState.DESYNC, entry(idConf, "www.exemple.test").getInternalData().getSyncState());
        zone.add("A www.exemple.test " + HOME);

        assertTrue(cloudflare.reload(USER, idConf).changes().isEmpty());

        assertEquals(SyncState.PENDING, entry(idConf, "www.exemple.test").getInternalData().getSyncState());
        assertNull(entry(idConf, "www.exemple.test").getInternalData().getLastError());
    }

    // ---------------------------------------------------------------- mettre à jour

    @Test
    void anUpdateShowsTheNewAddressAndEntersTheHistoryOnce() {
        zone.add("A www.exemple.test " + HOME);
        final String idConf = added();

        update(idConf, "www.exemple.test");
        update(idConf, "www.exemple.test");

        assertEquals(List.of("PATCH " + NEW_HOME), writes);
        assertEquals(List.of(new RecordType("A", NEW_HOME)), entry(idConf, "www.exemple.test").getRecordTypeList());
        assertEquals(List.of("www.exemple.test SYNCED A → " + NEW_HOME), history());
    }

    @Test
    void inASharedNameOnlyTheAddressOfThisMachineChanges() {
        zone.addAll(List.of("A www.exemple.test " + ELSEWHERE, "A www.exemple.test " + HOME));
        final String idConf = added();
        HistoryService.addressSeen(true, HOME);
        HistoryService.addressSeen(true, NEW_HOME);

        update(idConf, "www.exemple.test");
        update(idConf, "www.exemple.test");

        assertEquals(List.of("PATCH " + NEW_HOME), writes);
        assertEquals(List.of(new RecordType("A", ELSEWHERE), new RecordType("A", NEW_HOME)), entry(idConf, "www.exemple.test").getRecordTypeList());
        assertEquals(SyncState.SYNCED, entry(idConf, "www.exemple.test").getInternalData().getSyncState());
    }

    @Test
    void aSharedNameWhoseAddressesAreAllUnknownIsLeftAlone() {
        zone.addAll(List.of("A www.exemple.test " + ELSEWHERE, "A www.exemple.test " + HOME));
        final String idConf = added();
        HistoryService.addressSeen(true, NEW_HOME);

        update(idConf, "www.exemple.test");

        assertEquals(List.of(), writes);
        final DnsEntry www = entry(idConf, "www.exemple.test");
        assertEquals(SyncState.ERROR, www.getInternalData().getSyncState());
        assertTrue(www.getInternalData().getLastError().contains("Mettez " + NEW_HOME), www.getInternalData().getLastError());

        zone.set(1, "A www.exemple.test " + NEW_HOME);
        update(idConf, "www.exemple.test");

        assertEquals(List.of(), writes, "l'adresse posée à la main suffit");
        assertEquals(SyncState.SYNCED, entry(idConf, "www.exemple.test").getInternalData().getSyncState());
    }

    @Test
    void aNameTurnedIntoACnameIsMissingAndNotUpToDate() {
        zone.add("A www.exemple.test " + HOME);
        final String idConf = added();
        zone.set(0, "CNAME www.exemple.test ailleurs.test");

        update(idConf, "www.exemple.test");
        update(idConf, "www.exemple.test");

        final DnsEntry www = entry(idConf, "www.exemple.test");
        assertEquals(SyncState.DESYNC, www.getInternalData().getSyncState());
        assertEquals(List.of(new RecordType("A", HOME)), www.getRecordTypeList(), "ses dernières adresses connues restent");
        assertEquals(1, history().size(), "la panne s'inscrit à son début, pas à chaque cycle");
        assertEquals(List.of(), writes);
    }

    @Test
    void theEngineDoesNotUndoWhatWasDecidedDuringItsCall() {
        zone.addAll(List.of("A www.exemple.test " + HOME, "A gone.exemple.test " + HOME));
        final String idConf = added();
        final DnsEntry www = entry(idConf, "www.exemple.test");
        final DnsEntry gone = entry(idConf, "gone.exemple.test");
        follow(idConf, "www.exemple.test", false);
        new DnsListDataBase().deleteDns(USER, idConf, gone.getIdSubDomain());

        // le moteur termine avec ce qu'il avait lu avant
        sync(idConf, www);
        sync(idConf, gone);

        assertFalse(entry(idConf, "www.exemple.test").isDomainVerified());
        assertEquals(SyncState.SYNCED, entry(idConf, "www.exemple.test").getInternalData().getSyncState());
        assertNull(entry(idConf, "gone.exemple.test"));
        assertEquals(List.of("www.exemple.test SYNCED A → " + NEW_HOME), history(), "une entrée retirée n'y laisse rien");
    }

    @Test
    void anAccountOutsideTheServiceIsNotUpdated() {
        assertEquals(UpdateService.DomainUpdate.USER_INACTIVE,
                UpdateService.getInstanceUpdateService().updateDomainNow(USER, "conf"));
    }

    // ----------------------------------------------------------------

    /** Ajoute la zone, toutes ses entrées suivies. */
    private String added() {
        final Zone read = cloudflare.read(USER, "zone1", TOKEN);
        read.records().getDnsList().forEach(entry -> entry.setDomainVerified(true));
        return cloudflare.create(USER, read).idConf();
    }

    private static DnsEntry entry(String idConf, String name) {
        return DnsConfigurationService.getAllConfigurationDNS(USER, idConf).getDnsList().stream()
                .filter(entry -> name.equals(entry.getSubDomainName())).findFirst().orElse(null);
    }

    private static void follow(String idConf, String name, boolean followed) {
        final DnsEntry entry = entry(idConf, name);
        entry.setDomainVerified(followed);
        DnsConfigurationService.addConfigurationDNS(USER, idConf, entry);
    }

    private static void update(String idConf, String name) {
        sync(idConf, entry(idConf, name));
    }

    private static void sync(String idConf, DnsEntry entry) {
        InstantUpdate.syncEntry(entry, InstantUpdate.openZone(RegisterNormalised.CloudFlare, new Setting(), USER, idConf, new PublicAddresses(USER)),
                USER, idConf, changed -> {
                });
    }

    private static List<String> history() {
        return HistoryService.changes(10).stream()
                .map((EntryChange change) -> change.name() + " " + change.state() + " " + change.detail()).toList();
    }
}
