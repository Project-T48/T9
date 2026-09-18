package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.records.InternalSetting;
import com.projectt48.T9.service.InternalSettingService;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.ButtonClass;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.FormComposant;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.row.ButtonRow;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.row.IntegerFieldRow;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.row.ToggleButtonRow;
import com.projectt48.vaadinUi.vaadinComposant.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;

import com.projectt48.T9.service.ServiceInstaller;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;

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

        final Rules rules = new Rules();
        final FormComposant form = new FormComposant();
        form.add(rules.createTitle(context.translate("T9PanelServer")),
                rules.createRuleLabelLeft(context.translate("T9PanelActivePort") + " : " + active.portServer()));
        pending.ifPresent(value -> form.add(rules.createRuleLabelGuidelineGrey(
                context.translate("CsBannerPending") + " server — " + context.translate("T9PanelPort") + " " + value.portServer())));

        final Button save = new Button(context.translate("T9PanelSave"), event -> save());
        form.createMultiColumnRow(false,
                new IntegerFieldRow(context.translate("T9PanelPort"), context.translate("T9PanelPortHelp"), port, true),
                new ToggleButtonRow(context.translate("T9PanelCreateService"), context.translate("T9PanelCreateServiceHelp"), createService, true),
                new ToggleButtonRow(context.translate("T9PanelRunAtStartup"), context.translate("T9PanelRunAtStartupHelp"), runAtStartup, true),
                new ButtonRow(ButtonClass.buttonGreen, save, true));
        serviceSection(form);
        getContent().add(form);
    }

    /**
     * Le service système — WinSW ou systemd —, géré ici seulement si le réglage actif
     * {@code createService} l'autorise.
     */
    private void serviceSection(FormComposant form) {
        final Rules rules = new Rules();
        form.add(rules.createRuleGuideLine(), rules.createBoldSpan(context.translate("T9PanelSystemService")));
        if (!ServiceInstaller.allowed()) {
            form.add(rules.createRuleLabelGuidelineGrey(context.translate("T9PanelSystemServiceDisabled")));
            return;
        }
        form.add(rules.createRuleLabelLeft(context.translate("T9PanelSystemServiceDirectory") + " : " + ServiceInstaller.directory()
                + (ServiceInstaller.windows() ? " — " + ServiceInstaller.WINSW_EXE : "")));
        form.add(new HorizontalLayout(
                PanelDialogs.button(context.translate("T9PanelServiceStatus"), ButtonClass.buttonGrey, () -> context.attempt(() ->
                        showResult("T9PanelServiceStatus", ServiceInstaller.status()))),
                PanelDialogs.button(context.translate("T9PanelServiceGenerate"), ButtonClass.buttonBlue, () -> context.attempt(() -> {
                    final Path file = ServiceInstaller.generate();
                    context.audit("service.generate", "system", file.toString());
                    PanelDialogs.showText(context, file.getFileName().toString(), readQuietly(file));
                })),
                PanelDialogs.button(context.translate("T9PanelServiceInstall"), ButtonClass.buttonGreen, () ->
                        PanelDialogs.confirmTyped(context, context.translate("T9PanelServiceInstall"),
                                context.translate("T9PanelServiceInstallConfirm"), "INSTALL", () -> {
                                    final ServiceInstaller.CommandResult result = ServiceInstaller.install();
                                    context.audit("service.install", "system", "code " + result.exitCode());
                                    showResult("T9PanelServiceInstall", result);
                                })),
                PanelDialogs.button(context.translate("T9PanelServiceUninstall"), ButtonClass.buttonRed, () ->
                        PanelDialogs.confirmTyped(context, context.translate("T9PanelServiceUninstall"),
                                context.translate("T9PanelServiceUninstallConfirm"), "UNINSTALL", () -> {
                                    final ServiceInstaller.CommandResult result = ServiceInstaller.uninstall();
                                    context.audit("service.uninstall", "system", "code " + result.exitCode());
                                    showResult("T9PanelServiceUninstall", result);
                                }))));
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
