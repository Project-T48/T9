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
    dashboard("T9PanelDashboard", T9DashboardPart::new),
    engine("T9PanelEngineTitle", T9EnginePart::new),
    serviceUsers("T9PanelUsers", T9ServiceUsersPart::new),
    userSettings("T9PanelUserSettings", T9UserSettingsPart::new),
    registrars("T9PanelRegistrars", T9RegistrarsPart::new),
    dnsEntries("T9PanelDns", T9DnsEntriesPart::new),
    network("T9PanelNetwork", T9NetworkPart::new),
    database("T9PanelDatabase", T9DatabasePart::new),
    server("T9PanelServer", T9ServerPart::new),
    pendingChanges("CsPendingTitle", PendingChangesPart::new),
    history("CsHistoryTitle", RevisionHistoryPart::new),
    auditLog("CsAuditTitle", AuditLogPart::new),
    snapshot("CsSnapshotTitle", SnapshotPart::new),
    system("CsSystemTitle", SystemPart::new),
    logs("CsLogsTitle", LogsPart::new);

    private final String titleKey;
    private final Function<PanelContext, Component> factory;

    T9Page(String titleKey, Function<PanelContext, Component> factory) {
        this.titleKey = titleKey;
        this.factory = factory;
    }

    public static List<PanelPage> all() {
        return Arrays.stream(values()).map(page -> new PanelPage(page.titleKey, page.factory)).toList();
    }

    /** T9 ne se redéploie pas à chaud : ses changements passent par un redémarrage. */
    static PanelContext context() {
        return new PanelContext(T9ConfigStore.store(), T9ConfigStore.snapshots(), T9ConfigStore.restart(),
                key -> I18n.translate(I18n.Bundle.general, key), T9ConfigStore::currentActor, null,
                Arrays.stream(LogChannel.values()).map(LogChannel::getValue).toList());
    }
}
