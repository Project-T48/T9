package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.BootReport;
import com.projectt48.T9.context.AccountBootstrap;
import com.projectt48.T9.records.InternalSetting;
import com.projectt48.T9.service.InternalSettingService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import static com.projectt48.T9.service.UpdateService.getInstanceUpdateService;

/**
 * L'état du service : moteur de mise à jour DDNS, réglage du serveur en service, dernier démarrage
 * vu par le socle de configuration.
 */
public final class T9DashboardPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final Rules rules = new Rules();
    private final FormComponent form = new FormComponent();

    public T9DashboardPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        final InternalSetting setting = InternalSettingService.loadConfiguration();
        form.add(rules.createTitle(context.translate("T9PanelDashboard")));
        line("T9PanelRealm", AccountBootstrap.realmId());
        line("T9PanelEngine", context.translate(getInstanceUpdateService().isServiceRunning() ? "T9PanelEngineRunning" : "T9PanelEngineStopped"));
        line("T9PanelActivePort", InternalSettingService.listeningPortText());
        line("T9PanelRunAtStartup", context.translate(setting.runServiceInStartupApp() ? "CsYes" : "CsNo"));

        final BootReport report = context.store().lastBootReport();
        line("T9PanelLastBoot", report == null ? "—"
                : PanelContext.formatTime(report.timestamp()) + " — " + context.translate("T9PanelLastBootCounts")
                .formatted(report.promoted().size(), report.failed().size(), report.adopted().size()));
        line("CsPendingTitle", context.store().sections().stream().filter(context.store()::hasPending).count());
        line("CsSystemSupervised", context.translate(context.restart().isSupervised() ? "CsYes" : "CsNo"));
        getContent().add(form);
    }

    private void line(String key, Object value) {
        form.add(rules.createRuleLabelLeft(context.translate(key)), rules.createBoldSpan(String.valueOf(value)));
    }
}
