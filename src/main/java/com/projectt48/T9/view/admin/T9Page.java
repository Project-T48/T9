package com.projectt48.T9.view.admin;

import com.projectt48.T9.context.I18n;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.panel.AuditLogPart;
import com.projectt48.T9.view.panel.LogsPart;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelEntry;
import com.projectt48.T9.view.panel.PanelPage;
import com.projectt48.T9.view.panel.PendingChangesPart;
import com.projectt48.T9.view.panel.RevisionHistoryPart;
import com.projectt48.T9.view.panel.SnapshotPart;
import com.projectt48.T9.view.panel.SystemPart;
import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.projectt48.vaadinUi.utils.FontAwesomeStyle;
import com.vaadin.flow.component.Component;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * Les pages de la console de T9, rangées en entrées de menu. T9 est un service réservé au
 * développement : administration, développement et gestion DDNS — anciens écrans d'enregistrement et de
 * réglages compris — forment un seul centre, ouvert au rôle {@code DEV}.
 *
 * <p>La première page d'une entrée a l'adresse de l'entrée. Une adresse publiée ne change plus : elle est
 * dans des favoris.
 */
public enum T9Page {
    overview(Entry.overview, "", "T9PanelOverview", "gauge-high", T9OverviewPart::new),
    registrars(Entry.domains, "", "T9PanelRegistrars", "globe", T9RegistrarsPart::new),
    dnsEntries(Entry.domains, "entrees-dns", "T9PanelDns", "sitemap", T9DnsEntriesPart::new),
    dnsHistory(Entry.domains, "historique", "T9PanelHistory", "timeline", T9HistoryPart::new),
    serviceUsers(Entry.accounts, "", "T9PanelUsers", "users", T9ServiceUsersPart::new),
    userSettings(Entry.accounts, "preferences", "T9PanelUserSettings", "sliders", T9UserSettingsPart::new),
    engine(Entry.engine, "", "T9PanelEngineTitle", "gears", T9EnginePart::new),
    network(Entry.network, "", "T9PanelNetwork", "network-wired", T9NetworkPart::new),
    database(Entry.database, "", "T9PanelH2Console", "terminal", T9DatabasePart::new),
    backups(Entry.database, "sauvegardes", "T9PanelBackups", "box-archive", T9BackupsPart::new),
    server(Entry.configuration, "", "T9PanelServer", "server", T9ServerPart::new),
    pendingChanges(Entry.configuration, "en-attente", "CsPendingTitle", "hourglass-half", PendingChangesPart::new),
    history(Entry.configuration, "historique", "CsHistoryTitle", "clock-rotate-left", RevisionHistoryPart::new),
    snapshot(Entry.configuration, "instantanes", "CsSnapshotTitle", "camera", SnapshotPart::new),
    system(Entry.monitoring, "", "CsSystemTitle", "microchip", SystemPart::new),
    alerts(Entry.monitoring, "alertes", "T9PanelAlerts", "bullhorn", T9AlertsPart::new),
    auditLog(Entry.monitoring, "audit", "CsAuditTitle", "clipboard-list", AuditLogPart::new),
    logs(Entry.monitoring, "journaux", "CsLogsTitle", "file-lines", LogsPart::new);

    /** Les entrées du menu, dans l'ordre où elles s'affichent. */
    private enum Entry {
        overview("", "T9PanelOverview", "gauge-high"),
        domains("domaines", "T9PanelDomains", "globe"),
        accounts("comptes", "T9PanelAccounts", "users"),
        engine("moteur", "T9PanelEngineTitle", "gears"),
        network("reseau", "T9PanelNetwork", "network-wired"),
        database("base-de-donnees", "T9PanelDatabase", "database"),
        configuration("configuration", "T9PanelConfiguration", "screwdriver-wrench"),
        monitoring("suivi", "T9PanelMonitoring", "chart-line");

        private final String path;
        private final String titleKey;
        private final String icon;

        Entry(String path, String titleKey, String icon) {
            this.path = path;
            this.titleKey = titleKey;
            this.icon = icon;
        }
    }

    private final Entry entry;
    private final String path;
    private final String titleKey;
    private final String icon;
    private final Function<PanelContext, Component> factory;

    T9Page(Entry entry, String path, String titleKey, String icon, Function<PanelContext, Component> factory) {
        this.entry = entry;
        this.path = path;
        this.titleKey = titleKey;
        this.icon = icon;
        this.factory = factory;
    }

    static List<PanelEntry> entries() {
        return Arrays.stream(Entry.values())
                .map(entry -> new PanelEntry(entry.path, entry.titleKey, icon(entry.icon), Arrays.stream(values())
                        .filter(page -> page.entry == entry)
                        .map(page -> new PanelPage(page.path, page.titleKey, icon(page.icon), page.factory))
                        .toList()))
                .toList();
    }

    String address() {
        return PanelEntry.address(T9DevCenter.ROUTE, entry.path, path);
    }

    private static FontAwesomeIcon icon(String name) {
        return FontAwesomeIcon.of(FontAwesomeStyle.SOLID, name);
    }

    /** T9 ne se redéploie pas à chaud : ses changements passent par un redémarrage. */
    static PanelContext context() {
        return new PanelContext(T9ConfigStore.store(), T9ConfigStore.snapshots(), T9ConfigStore.restart(),
                key -> I18n.translate(I18n.Bundle.general, key), T9ConfigStore::currentActor, T9Names::of, null,
                Arrays.stream(LogChannel.values()).map(LogChannel::getValue).toList());
    }
}
