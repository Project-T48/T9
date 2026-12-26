package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.records.IpProviderSetting;
import com.projectt48.T9.records.NetworkDetectorSetting;
import com.projectt48.T9.service.NetworkChangeDetector;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.IntegerFieldRow;
import com.projectt48.vaadinUi.components.form.row.TextFieldRow;
import com.projectt48.vaadinUi.components.form.row.ToggleButtonRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;

/**
 * Le réseau : détecteur de changement d'interface (marche, arrêt, intervalles) et appels aux
 * fournisseurs d'IP publique. Sections {@code networkDetector} et {@code ipProviders}, à chaud.
 */
public final class T9NetworkPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final Span state = new Span();
    private final IntegerField poll = new IntegerField();
    private final IntegerField stabilization = new IntegerField();
    private final Checkbox runAtStartup = new Checkbox();
    private final IntegerField timeout = new IntegerField();
    private final TextField userAgent = new TextField();

    public T9NetworkPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        final NetworkDetectorSetting detector = context.store().active(T9ConfigStore.NETWORK_DETECTOR);
        poll.setMin(1);
        poll.setMax(3600);
        poll.setValue(detector.pollSeconds());
        stabilization.setMin(0);
        stabilization.setMax(600);
        stabilization.setValue(detector.stabilizationSeconds());
        runAtStartup.setValue(detector.runAtStartup());

        final IpProviderSetting providers = context.store().active(T9ConfigStore.IP_PROVIDERS);
        timeout.setMin(1);
        timeout.setMax(60);
        timeout.setValue(providers.timeoutSeconds());
        userAgent.setValue(providers.userAgent());

        final NetworkChangeDetector instance = NetworkChangeDetector.getInstance();
        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("T9PanelNetwork")), state);
        form.createMultiColumnRow(
                PanelDialogs.action(context.translate("T9PanelDetectorStart"), ButtonClass.buttonGreen, () -> detector("ddns.detector.start", instance::start)),
                PanelDialogs.action(context.translate("T9PanelDetectorStop"), ButtonClass.buttonRed, () -> detector("ddns.detector.stop", instance::stop)),
                PanelDialogs.action(context.translate("T9PanelDetectorRestart"), ButtonClass.buttonBlue, () -> detector("ddns.detector.restart", instance::restart)));
        form.add(new IntegerFieldRow(context.translate("T9PanelPoll"), context.translate("T9PanelPollHelp"), poll).setLabelPosition(LabelPosition.ASIDE),
                new IntegerFieldRow(context.translate("T9PanelStabilization"), context.translate("T9PanelStabilizationHelp"), stabilization).setLabelPosition(LabelPosition.ASIDE),
                new ToggleButtonRow(context.translate("T9PanelDetectorAtStartup"), context.translate("T9PanelDetectorAtStartupHelp"), runAtStartup).setLabelPosition(LabelPosition.ASIDE),
                new ButtonRow(ButtonClass.buttonGreen, new Button(context.translate("T9PanelSaveNow"), event -> saveDetector())),
                rules.createRuleGuideLine(),
                rules.createTitle(context.translate("T9PanelIpProviders")),
                new IntegerFieldRow(context.translate("T9PanelTimeout"), context.translate("T9PanelTimeoutHelp"), timeout).setLabelPosition(LabelPosition.ASIDE),
                new TextFieldRow(context.translate("T9PanelUserAgent"), context.translate("T9PanelUserAgentHelp"), userAgent).setLabelPosition(LabelPosition.ASIDE),
                new ButtonRow(ButtonClass.buttonGreen, new Button(context.translate("T9PanelSaveNow"), event -> saveProviders())));
        getContent().add(form);
        refresh();
    }

    private void refresh() {
        state.setText(context.translate("T9PanelDetector") + " : "
                + context.translate(NetworkChangeDetector.getInstance().isRunning() ? "T9PanelEngineRunning" : "T9PanelEngineStopped"));
    }

    private void detector(String action, Runnable gesture) {
        context.attempt(() -> {
            gesture.run();
            context.audit(action, "networkDetector", "console");
            refresh();
        });
    }

    private void saveDetector() {
        if (poll.isEmpty() || stabilization.isEmpty()) return;
        context.attempt(() -> {
            context.store().activate(T9ConfigStore.NETWORK_DETECTOR,
                    new NetworkDetectorSetting(poll.getValue(), stabilization.getValue(), runAtStartup.getValue()),
                    ApplyMode.HOT, context.currentActor(), "console");
            PanelDialogs.notify(context.translate("T9PanelSaved"), true);
            refresh();
        });
    }

    private void saveProviders() {
        if (timeout.isEmpty()) return;
        context.attempt(() -> {
            context.store().activate(T9ConfigStore.IP_PROVIDERS,
                    new IpProviderSetting(timeout.getValue(), userAgent.getValue().trim()),
                    ApplyMode.HOT, context.currentActor(), "console");
            PanelDialogs.notify(context.translate("T9PanelSaved"), true);
        });
    }
}
