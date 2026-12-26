package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.records.InternalSetting;
import com.projectt48.T9.service.InternalSettingService;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.feedback.Callout;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.IntegerFieldRow;
import com.projectt48.vaadinUi.components.form.row.ToggleButtonRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;

import com.projectt48.T9.service.ServiceInstaller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * La section {@code server} : port d'écoute et options de service. Lue une fois, au démarrage du
 * serveur : toute modification est déposée et prend effet au redémarrage suivant.
 */
public final class T9ServerPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final IntegerField port = new IntegerField();
    private final Checkbox createService = new Checkbox();
    private final Checkbox runAtStartup = new Checkbox();

    public T9ServerPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        final InternalSetting active = InternalSettingService.loadConfiguration();
        final Optional<InternalSetting> pending = context.store().pending(T9ConfigStore.SERVER);
        final InternalSetting shown = pending.orElse(active);

        port.setMin(1);
        port.setMax(65535);
        port.setStepButtonsVisible(true);
        port.setValue(shown.portServer());
        createService.setValue(shown.createService());
        runAtStartup.setValue(shown.runServiceInStartupApp());

        final SpecSheet facts = new SpecSheet().add(context.translate("T9PanelActivePort"), InternalSettingService.listeningPortText());
        pending.ifPresent(value -> facts.add(context.translate("T9PanelNextPort"), String.valueOf(value.portServer())));

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("T9PanelServer")),
                facts);

        final Button save = new Button(context.translate("T9PanelSave"), event -> save());
        form.add(new IntegerFieldRow(context.translate("T9PanelPort"), context.translate("T9PanelPortHelp"), port).setLabelPosition(LabelPosition.ASIDE),
                new ToggleButtonRow(context.translate("T9PanelCreateService"), context.translate("T9PanelCreateServiceHelp"), createService).setLabelPosition(LabelPosition.ASIDE),
                new ToggleButtonRow(context.translate("T9PanelRunAtStartup"), context.translate("T9PanelRunAtStartupHelp"), runAtStartup).setLabelPosition(LabelPosition.ASIDE),
                new ButtonRow(ButtonClass.buttonGreen, save));
        serviceSection(form);
        getContent().add(form);
    }

    /**
     * Le service système — WinSW ou systemd —, géré ici seulement si le réglage actif
     * {@code createService} l'autorise.
     */
    private void serviceSection(FormComponent form) {
        final Rules rules = new Rules();
        form.add(rules.createRuleGuideLine(), rules.createBoldSpan(context.translate("T9PanelSystemService")));
        if (!ServiceInstaller.allowed()) {
            form.add(Callout.builder(Tone.INFO, context.translate("T9PanelSystemServiceDisabled")).build());
            return;
        }
        form.add(rules.createRuleLabelLeft(context.line("T9PanelSystemServiceDirectory", ServiceInstaller.directory()
                + (ServiceInstaller.windows() ? " — " + ServiceInstaller.WINSW_EXE : ""))));
        form.createMultiColumnRow(
                PanelDialogs.action(context.translate("T9PanelServiceStatus"), ButtonClass.buttonGrey, () -> context.attempt(() ->
                        showResult("T9PanelServiceStatus", ServiceInstaller.status()))),
                PanelDialogs.action(context.translate("T9PanelServiceGenerate"), ButtonClass.buttonBlue, () -> context.attempt(() -> {
                    final Path file = ServiceInstaller.generate();
                    context.audit("service.generate", "system", file.toString());
                    PanelDialogs.showText(context, file.getFileName().toString(), readQuietly(file));
                })),
                PanelDialogs.action(context.translate("T9PanelServiceInstall"), ButtonClass.buttonGreen, () ->
                        PanelDialogs.confirmTyped(context, context.translate("T9PanelServiceInstall"),
                                context.translate("T9PanelServiceInstallConfirm"), context.translate("WordInstall"), () -> {
                                    final ServiceInstaller.CommandResult result = ServiceInstaller.install();
                                    context.audit("service.install", "system", "code " + result.exitCode());
                                    showResult("T9PanelServiceInstall", result);
                                })),
                PanelDialogs.action(context.translate("T9PanelServiceUninstall"), ButtonClass.buttonRed, () ->
                        PanelDialogs.confirmTyped(context, context.translate("T9PanelServiceUninstall"),
                                context.translate("T9PanelServiceUninstallConfirm"), context.translate("WordUninstall"), () -> {
                                    final ServiceInstaller.CommandResult result = ServiceInstaller.uninstall();
                                    context.audit("service.uninstall", "system", "code " + result.exitCode());
                                    showResult("T9PanelServiceUninstall", result);
                                })));
    }

    private void showResult(String key, ServiceInstaller.CommandResult result) {
        PanelDialogs.showText(context, context.translate(key) + " — code " + result.exitCode(), result.output());
    }

    private static String readQuietly(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            return e.getMessage();
        }
    }

    private void save() {
        if (port.isEmpty() || port.isInvalid()) {
            PanelDialogs.notify(context.translate("T9PanelPortInvalid"), false);
            return;
        }
        context.attempt(() -> {
            InternalSettingService.saveConfiguration(
                    new InternalSetting(port.getValue(), createService.getValue(), runAtStartup.getValue()),
                    ApplyMode.RESTART, context.currentActor());
            PanelDialogs.notify(context.translate("T9PanelSavedPending"), true);
        });
    }
}
