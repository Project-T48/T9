package com.projectt48.T9.view.ddns;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.ProviderIpV4;
import com.projectt48.T9.enums.ProviderIpV6;
import com.projectt48.T9.enums.UpdateFrequency;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.service.SettingService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.CheckboxRow;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.form.row.TextFieldRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.function.SerializableBiConsumer;


import static com.projectt48.T9.service.UpdateService.getInstanceUpdateService;

/**
 * Les préférences DDNS d'un compte : adresse IP publique et fournisseurs interrogés, fréquence des mises à
 * jour, type d'adresse par défaut. Chaque valeur s'enregistre dès qu'elle change.
 *
 * <p>La première mise à jour immédiate et la création des enregistrements manquants sont des décisions
 * d'administration : elles n'apparaissent que dans la console.
 */
public final class T9SettingsForm extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final String idUser;

    public T9SettingsForm(PanelContext context, String idUser) {
        this.context = context;
        this.idUser = idUser;
        getContent().setPadding(false);
        context.attempt(this::build);
    }

    private void build() {
        final Setting setting = SettingService.getConfigurationSetting(idUser);
        final Rules rules = new Rules();
        final FormComponent form = new FormComponent(LabelPosition.ASIDE);

        // --- adresse IP publique
        final TextField ipV4 = readOnly("IPv4", "settingSearchIPv4");
        final TextField ipV6 = readOnly("IPv6", "settingSearchIPv6");
        final UI ui = UI.getCurrent();
        PublicIpLookup.start(ui, idUser, true, found -> ipV4.setValue(found != null ? found : context.translate("settingNoIPv4")));
        PublicIpLookup.start(ui, idUser, false, found -> ipV6.setValue(found != null ? found : context.translate("settingNoIPv6")));

        final Select<ProviderIpV4> providerV4 = select(ProviderIpV4.values(), context::label);
        bind(idUser, "ipV4", providerV4, setting.getIpV4(), Setting::setIpV4);
        final Select<ProviderIpV6> providerV6 = select(ProviderIpV6.values(), context::label);
        bind(idUser, "ipV6", providerV6, setting.getIpV6(), Setting::setIpV6);

        form.add(rules.createBoldSpan(context.translate("settingTitlePartIp")));
        // Les deux adresses côte à côte, sans libellé de ligne : en TOP, elles occupent leur colonne
        // au lieu d'être poussées dans celle des champs.
        form.createMultiColumnRow(new TextFieldRow(ipV4).setLabelPosition(LabelPosition.TOP),
                new TextFieldRow(ipV6).setLabelPosition(LabelPosition.TOP));
        form.add(new SelectRow<>(context.translate("settingShemaSearchIPv4"), context.translate("settingShemaSearchIPv4Help"), providerV4),
                new SelectRow<>(context.translate("settingShemaSearchIPv6"), context.translate("settingShemaSearchIPv6Help"), providerV6));

        // --- mises à jour
        final Select<UpdateFrequency> frequency = select(UpdateFrequency.values(), context::label);
        bind(idUser, "updateFrequency", frequency, setting.getUpdateFrequency(), (target, value) -> {
            target.setUpdateFrequency(value);
            getInstanceUpdateService().updateDelay(idUser, value.getDelay());
        });

        form.add(rules.createRuleGuideLine(), rules.createBoldSpan(context.translate("settingTitlePartService")));
        if (context.forOperators()) {
            final Checkbox firstRun = new Checkbox();
            bind(idUser, "firstRunRunning", firstRun, setting.isFirstRunRunning(), Setting::setFirstRunRunning);
            form.add(new CheckboxRow(context.translate("settingFirstUpdateNoDelay"), context.translate("settingFirstUpdateNoDelayHelp"), firstRun));
        }
        form.add(new SelectRow<>(context.translate("settingUpdateDelay"), context.translate("settingUpdateDelayHelp"), frequency));

        // --- registrars
        final Select<IpSupport> ipType = select(IpSupport.values(), context::label);
        bind(idUser, "ipTypeVerify", ipType, setting.getIpTypeVerify(), Setting::setIpTypeVerify);

        form.add(rules.createRuleGuideLine(), rules.createBoldSpan(context.translate("settingTitlePartRegister")));
        if (context.forOperators()) {
            final Checkbox permitCreate = new Checkbox();
            bind(idUser, "permitCreateEntry", permitCreate, setting.isPermitCreateEntry(), Setting::setPermitCreateEntry);
            form.add(new CheckboxRow(context.translate("settingCreateEntry"), context.translate("settingCreateEntryHelp"), permitCreate));
        }
        form.add(new SelectRow<>(context.translate("settingDefaultIpUpdate"), context.translate("settingDefaultIpUpdateHelp"), ipType));

        getContent().add(form);
    }

    /**
     * Le seul chemin d'écriture de la page : une valeur changée par l'utilisateur est appliquée aux
     * réglages relus en base, journalisée, puis confirmée.
     */
    private <C extends AbstractField<C, V>, V> void bind(String idUser, String name, C field, V initial,
                                                        SerializableBiConsumer<Setting, V> apply) {
        field.setValue(initial);
        field.addValueChangeListener(event -> {
            if (!event.isFromClient() || event.getValue() == null) return;
            context.attempt(() -> {
                SettingService.updateSetting(idUser, target -> apply.accept(target, event.getValue()));
                context.audit("ddns.setting." + name, idUser, String.valueOf(event.getValue()));
                PanelDialogs.notify(context.translate("otherSnackbarMAJreussite"), true);
            });
        });
    }

    private static <T> Select<T> select(T[] values, com.vaadin.flow.component.ItemLabelGenerator<T> label) {
        final Select<T> select = new Select<>();
        select.setItems(values);
        select.setItemLabelGenerator(label);
        return select;
    }

    /** Une adresse publique, sans libellé à l'écran : un lecteur d'écran, lui, dit laquelle. */
    private TextField readOnly(String family, String searchingKey) {
        final TextField field = new TextField();
        field.setAriaLabel(context.line("T9PanelOverviewAddress", family));
        field.setWidthFull();
        field.setReadOnly(true);
        field.setValue(context.translate(searchingKey));
        return field;
    }
}
