package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.functions.IpLiteral;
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
import com.projectt48.vaadinUi.components.form.row.ComboBoxRow;
import com.projectt48.vaadinUi.components.form.row.IntegerFieldRow;
import com.projectt48.vaadinUi.components.form.row.TextFieldRow;
import com.projectt48.vaadinUi.components.form.row.ToggleButtonRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;

import com.projectt48.T9.service.ServiceInstaller;

import java.io.IOException;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * La section {@code server} : adresse et port d'écoute, serveur HTTPS placé devant, options de service. Lue une fois, au démarrage du
 * serveur : toute modification est déposée et prend effet au redémarrage suivant.
 */
public final class T9ServerPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final ComboBox<String> address = new ComboBox<>();
    private final IntegerField port = new IntegerField();
    private final TextField trustedProxies = new TextField();
    private final Checkbox createService = new Checkbox();
    private final Checkbox runAtStartup = new Checkbox();

    public T9ServerPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        final InternalSetting active = InternalSettingService.loadConfiguration();
        final Optional<InternalSetting> pending = context.store().pending(T9ConfigStore.SERVER);
        final InternalSetting shown = pending.orElse(active);

        address.setItems(addresses(shown.address()));
        address.setItemLabelGenerator(this::addressLabel);
        address.setAllowCustomValue(true);
        address.addCustomValueSetListener(event -> address.setValue(IpLiteral.of(event.getDetail())
                .map(InetAddress::getHostAddress).orElse(event.getDetail())));
        address.setValue(shown.address());
        trustedProxies.setValue(shown.trustedProxies());
        port.setMin(1);
        port.setMax(65535);
        port.setStepButtonsVisible(true);
        port.setValue(shown.portServer());
        createService.setValue(shown.createService());
        runAtStartup.setValue(shown.runServiceInStartupApp());

        final Optional<InetAddress> listening = InternalSettingService.listeningAddress();
        final SpecSheet facts = new SpecSheet()
                .add(context.translate("T9PanelActiveAddress"), listening.map(InetAddress::getHostAddress).map(this::addressLabel).orElse("—"))
                .add(context.translate("T9PanelActivePort"), InternalSettingService.listeningPortText());
        pending.ifPresent(value -> facts
                .add(context.translate("T9PanelNextAddress"), addressLabel(value.address()))
                .add(context.translate("T9PanelNextPort"), String.valueOf(value.portServer())));

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("T9PanelServer")),
                facts);
        if (listening.isPresent() && !listening.get().isLoopbackAddress() && active.trustedProxies().isEmpty()) {
            form.add(Callout.builder(Tone.WARNING, context.translate("T9PanelOpenInClear")).build());
        }

        final Button save = new Button(context.translate("T9PanelSave"), event -> save());
        form.add(new ComboBoxRow<>(context.translate("T9PanelAddress"), context.translate("T9PanelAddressHelp"), address).setLabelPosition(LabelPosition.ASIDE),
                new IntegerFieldRow(context.translate("T9PanelPort"), context.translate("T9PanelPortHelp"), port).setLabelPosition(LabelPosition.ASIDE),
                new TextFieldRow(context.translate("T9PanelTrustedProxies"), context.translate("T9PanelTrustedProxiesHelp"), trustedProxies).setLabelPosition(LabelPosition.ASIDE),
                new ToggleButtonRow(context.translate("T9PanelCreateService"), context.translate("T9PanelCreateServiceHelp"), createService).setLabelPosition(LabelPosition.ASIDE),
                new ToggleButtonRow(context.translate("T9PanelRunAtStartup"), context.translate("T9PanelRunAtStartupHelp"), runAtStartup).setLabelPosition(LabelPosition.ASIDE),
                new ButtonRow(ButtonClass.buttonGreen, save));
        serviceSection(form);
        getContent().add(form);
    }

    /** Les adresses que cette machine porte. Une autre se tape : la carte réseau peut être éteinte ou l'adresse à venir. */
    private static Set<String> addresses(String shown) {
        final Set<String> addresses = new LinkedHashSet<>(List.of(InternalSetting.THIS_MACHINE, InternalSetting.EVERY_ADDRESS));
        try {
            NetworkInterface.networkInterfaces().flatMap(NetworkInterface::inetAddresses)
                    .filter(found -> !found.isLoopbackAddress() && !found.isLinkLocalAddress())
                    .map(InetAddress::getHostAddress).sorted().forEach(addresses::add);
        } catch (SocketException unknown) {
            // les deux premières suffisent, les autres se tapent
        }
        addresses.add(shown);
        return addresses;
    }

    private String addressLabel(String value) {
        return switch (value) {
            case InternalSetting.THIS_MACHINE -> value + " — " + context.translate("T9PanelAddressThisMachine");
            case InternalSetting.EVERY_ADDRESS -> value + " — " + context.translate("T9PanelAddressEvery");
            default -> value;
        };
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
        if (IpLiteral.of(address.getValue()).isEmpty()) {
            PanelDialogs.notify(context.translate("T9PanelAddressInvalid"), false);
            return;
        }
        try {
            IpLiteral.list(trustedProxies.getValue());
        } catch (IllegalArgumentException invalid) {
            PanelDialogs.notify(context.translate("T9PanelTrustedProxiesInvalid"), false);
            return;
        }
        context.attempt(() -> {
            InternalSettingService.saveConfiguration(
                    new InternalSetting(port.getValue(), createService.getValue(), runAtStartup.getValue(),
                            address.getValue(), trustedProxies.getValue()),
                    ApplyMode.RESTART, context.currentActor());
            PanelDialogs.notify(context.translate("T9PanelSavedPending"), true);
        });
    }
}
