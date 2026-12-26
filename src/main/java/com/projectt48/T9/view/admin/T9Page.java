package com.projectt48.T9.view.admin;

import com.projectt48.T9.context.I18n;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.panel.AuditLogPart;
import com.projectt48.T9.view.panel.LogsPart;
import com.projectt48.T9.view.panel.PanelContext;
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
 * Les pages de la console de T9. T9 est un service réservé au développement : administration,
 * développement et gestion DDNS — anciens écrans d'enregistrement et de réglages compris — forment un
 * seul centre, ouvert au rôle {@code DEV}.
 */
public enum T9Page {
    dashboard("T9PanelDashboard", "gauge-high", T9DashboardPart::new),
    engine("T9PanelEngineTitle", "gears", T9EnginePart::new),
    serviceUsers("T9PanelUsers", "users", T9ServiceUsersPart::new),
    userSettings("T9PanelUserSettings", "sliders", T9UserSettingsPart::new),
    registrars("T9PanelRegistrars", "globe", T9RegistrarsPart::new),
    dnsEntries("T9PanelDns", "sitemap", T9DnsEntriesPart::new),
    network("T9PanelNetwork", "network-wired", T9NetworkPart::new),
    database("T9PanelDatabase", "database", T9DatabasePart::new),
    server("T9PanelServer", "server", T9ServerPart::new),
    pendingChanges("CsPendingTitle", "hourglass-half", PendingChangesPart::new),
    history("CsHistoryTitle", "clock-rotate-left", RevisionHistoryPart::new),
    auditLog("CsAuditTitle", "clipboard-list", AuditLogPart::new),
    snapshot("CsSnapshotTitle", "camera", SnapshotPart::new),
    system("CsSystemTitle", "microchip", SystemPart::new),
    logs("CsLogsTitle", "file-lines", LogsPart::new);

    private final String titleKey;
    private final String icon;
    private final Function<PanelContext, Component> factory;

    T9Page(String titleKey, String icon, Function<PanelContext, Component> factory) {
        this.titleKey = titleKey;
        this.icon = icon;
        this.factory = factory;
    }

    public static List<PanelPage> all() {
        return Arrays.stream(values())
                .map(page -> new PanelPage(page.titleKey, FontAwesomeIcon.of(FontAwesomeStyle.SOLID, page.icon), page.factory))
                .toList();
    }

    /** T9 ne se redéploie pas à chaud : ses changements passent par un redémarrage. */
    static PanelContext context() {
        return new PanelContext(T9ConfigStore.store(), T9ConfigStore.snapshots(), T9ConfigStore.restart(),
                key -> I18n.translate(I18n.Bundle.general, key), T9ConfigStore::currentActor, T9Names::of, null,
                Arrays.stream(LogChannel.values()).map(LogChannel::getValue).toList());
    }
}
