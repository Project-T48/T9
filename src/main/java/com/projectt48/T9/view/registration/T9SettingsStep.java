package com.projectt48.T9.view.registration;

import com.projectt48.T10.interfaces.RegistrationStepView;
import com.projectt48.T10.records.NewAccount;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.ProviderIpV4;
import com.projectt48.T9.enums.ProviderIpV6;
import com.projectt48.T9.enums.UpdateFrequency;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.service.SettingService;
import com.projectt48.logFacility.LogAPI;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.projectt48.vaadinUi.components.snackbar.SnackBar;
import com.vaadin.flow.component.ItemLabelGenerator;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import static com.projectt48.T9.service.UpdateService.getInstanceUpdateService;

/**
 * L'étape d'inscription de T9 : les réglages DDNS du compte, choisis par son titulaire plutôt que
 * laissés aux valeurs par défaut jusqu'à ce qu'un administrateur passe par le panel.
 *
 * <h2>Ce qu'elle demande, et ce qu'elle laisse</h2>
 * Ce que le titulaire sait de son réseau : la famille d'adresses à suivre, les fournisseurs qui la
 * détectent, la fréquence des mises à jour. La création automatique des enregistrements manquants
 * ({@code permitCreateEntry}) et la première mise à jour immédiate restent des décisions d'administration.
 * Le titulaire revient sur ses choix dans « Mes domaines », un administrateur sur tous dans la console : le
 * même formulaire, {@code T9SettingsForm}.
 *
 * <p>Un compte déjà réglé — par lui ou par un administrateur, avant que l'étape n'existe — passe sans
 * formulaire. Les autres partent des valeurs par défaut.
 *
 * <p><b>Ne pas renommer cette classe</b> : T10 identifie l'étape par son nom qualifié, et un nouveau
 * nom la redemanderait à tous les comptes.
 */
public class T9SettingsStep extends Composite<VerticalLayout> implements RegistrationStepView {

    private final Select<IpSupport> ipType = select(IpSupport.values(), I18n::label);
    private final Select<ProviderIpV4> providerV4 = select(ProviderIpV4.values(), I18n::label);
    private final Select<ProviderIpV6> providerV6 = select(ProviderIpV6.values(), I18n::label);
    private final Select<UpdateFrequency> frequency = select(UpdateFrequency.values(), I18n::label);

    public T9SettingsStep() {
        getContent().setPadding(false);
        getContent().setMargin(false);
    }

    @Override
    public void initialise(NewAccount account, Runnable onComplete) {
        final Setting current;
        try {
            if (SettingService.hasStoredSettings(account.idUser())) {
                // Déjà réglé : T10 accepte que l'étape se déclare faite d'ici (contrat de RegistrationStepView)
                onComplete.run();
                return;
            }
            // Ce sous quoi le compte vit aujourd'hui : les valeurs par défaut
            current = SettingService.getConfigurationSetting(account.idUser());
        } catch (IllegalStateException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "T9SettingsStep : réglages illisibles pour " + account.idUser(), e);
            getContent().add(new Rules().createRuleLabelLeft(t("T9SettingsStepUnavailable")));
            return;
        }
        getContent().add(form(account, onComplete, current));
    }

    private FormComponent form(NewAccount account, Runnable onComplete, Setting current) {
        ipType.setValue(current.getIpTypeVerify());
        providerV4.setValue(current.getIpV4());
        providerV6.setValue(current.getIpV6());
        frequency.setValue(current.getUpdateFrequency());

        final Rules rules = new Rules();
        final Button save = new Button(t("T9SettingsStepSave"));
        final FormComponent form = new FormComponent()
                .add(rules.createRuleLabelLeft(t("T9SettingsStepIntro")),
                        new SelectRow<>(t("settingDefaultIpUpdate"), t("settingDefaultIpUpdateHelp"), ipType),
                        new SelectRow<>(t("settingShemaSearchIPv4"), t("settingShemaSearchIPv4Help"), providerV4),
                        new SelectRow<>(t("settingShemaSearchIPv6"), t("settingShemaSearchIPv6Help"), providerV6),
                        new SelectRow<>(t("settingUpdateDelay"), t("settingUpdateDelayHelp"), frequency),
                        new ButtonRow(ButtonClass.buttonGreen, save));
        form.setSubmitButton(save);
        form.addSubmitListener(submit -> save(account, onComplete, save));
        return form;
    }

    private void save(NewAccount account, Runnable onComplete, Button save) {
        save.setEnabled(false);
        try {
            final Setting saved = SettingService.updateSetting(account.idUser(), setting -> {
                setting.setIpTypeVerify(ipType.getValue());
                setting.setIpV4(providerV4.getValue());
                setting.setIpV6(providerV6.getValue());
                setting.setUpdateFrequency(frequency.getValue());
            });
            // La connexion qui a mené ici a pu rattacher le compte au moteur avec l'ancienne
            // fréquence : il prend la nouvelle tout de suite (sans effet s'il n'est pas suivi).
            getInstanceUpdateService().updateDelay(account.idUser(), saved.getUpdateFrequency().getDelay());
        } catch (RuntimeException e) {
            LogAPI.errorFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "T9SettingsStep : réglages non écrits pour " + account.idUser(), e);
            new SnackBar(t("T9SettingsStepUnavailable"), SnackBar.Type.ERROR).show();
            save.setEnabled(true);
            return;
        }
        // Le seul geste qui termine l'étape, une fois les réglages écrits et pas avant.
        onComplete.run();
    }

    private static <T> Select<T> select(T[] values, ItemLabelGenerator<T> label) {
        final Select<T> select = new Select<>();
        select.setItems(values);
        select.setItemLabelGenerator(label);
        select.setEmptySelectionAllowed(false);
        select.setWidthFull();
        return select;
    }

    private static String t(String key) {
        return I18n.translate(I18n.Bundle.general, key);
    }
}
