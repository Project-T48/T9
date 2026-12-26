package com.projectt48.T9.view.admin;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.ProviderIpV4;
import com.projectt48.T9.enums.ProviderIpV6;
import com.projectt48.T9.enums.UpdateFrequency;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.service.ServiceUtil;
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
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.function.SerializableBiConsumer;

import java.util.List;
import com.vaadin.flow.component.UIDetachedException;

import static com.projectt48.T9.service.UpdateService.getInstanceUpdateService;

/**
 * Les préférences DDNS d'un utilisateur : adresse IP publique et fournisseurs interrogés, fréquence et
 * première mise à jour, création d'entrées et type d'adresse par défaut. Reprend l'ancien écran de
 * réglages ; l'activation du service par utilisateur est sur la page « Utilisateurs », le détecteur de
 * réseau sur la page « Réseau ».
 */
public final class T9UserSettingsPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final Select<String> user = new Select<>();
    private final Div body = new Div();

    public T9UserSettingsPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);
        body.setWidthFull();

        user.addValueChangeListener(event -> render());

        final FormComponent form = new FormComponent(LabelPosition.ASIDE);
        form.add(new Rules().createTitle(context.translate("T9PanelUserSettings")),
                new SelectRow<>(context.translate("T9PanelUser"), context.translate("T9PanelUserHelp"), user));
        // à côté et non dedans : les réglages sont un formulaire, et HTML n'en admet pas un dans un autre
        getContent().add(form, body);

        final List<String> users = T9UserSelect.users(context);
        user.setItems(users);
        if (!users.isEmpty()) user.setValue(users.getFirst());
    }

    private void render() {
        body.removeAll();
        if (user.isEmpty()) return;
        final String idUser = user.getValue();
        final Setting setting = SettingService.getConfigurationSetting(idUser);
        final Rules rules = new Rules();
        final FormComponent form = new FormComponent(LabelPosition.ASIDE);

        // --- adresse IP publique
        final TextField ipV4 = readOnly(context.translate("settingSearchIPv4"));
        final TextField ipV6 = readOnly(context.translate("settingSearchIPv6"));
        fetchPublicIp(idUser, ipV4, ipV6);

        final Select<ProviderIpV4> providerV4 = select(ProviderIpV4.values(), ProviderIpV4::getFriendlyName);
        bind(idUser, "ipV4", providerV4, setting.getIpV4(), Setting::setIpV4);
        final Select<ProviderIpV6> providerV6 = select(ProviderIpV6.values(), ProviderIpV6::getFriendlyName);
        bind(idUser, "ipV6", providerV6, setting.getIpV6(), Setting::setIpV6);

        form.add(rules.createBoldSpan(context.translate("settingTitlePartIp")));
        // Les deux adresses côte à côte, sans libellé de ligne : en TOP, elles occupent leur colonne
        // au lieu d'être poussées dans celle des champs.
        form.createMultiColumnRow(new TextFieldRow(ipV4).setLabelPosition(LabelPosition.TOP),
                new TextFieldRow(ipV6).setLabelPosition(LabelPosition.TOP));
        form.add(new SelectRow<>(context.translate("settingShemaSearchIPv4"), context.translate("settingShemaSearchIPv4Help"), providerV4),
                new SelectRow<>(context.translate("settingShemaSearchIPv6"), context.translate("settingShemaSearchIPv6Help"), providerV6));

        // --- mises à jour
        final Checkbox firstRun = new Checkbox();
        bind(idUser, "firstRunRunning", firstRun, setting.isFirstRunRunning(), Setting::setFirstRunRunning);
        final Select<UpdateFrequency> frequency = select(UpdateFrequency.values(), value -> value.getName() + " (" + value.getDelayFriendlyName() + ")");
        bind(idUser, "updateFrequency", frequency, setting.getUpdateFrequency(), (target, value) -> {
            target.setUpdateFrequency(value);
            getInstanceUpdateService().updateDelay(idUser, value.getDelay());
        });

        form.add(rules.createRuleGuideLine(), rules.createBoldSpan(context.translate("settingTitlePartService")),
                new CheckboxRow(context.translate("settingFirstUpdateNoDelay"), context.translate("settingFirstUpdateNoDelayHelp"), firstRun),
                new SelectRow<>(context.translate("settingUpdateDelay"), context.translate("settingUpdateDelayHelp"), frequency));

        // --- registrars
        final Checkbox permitCreate = new Checkbox();
        bind(idUser, "permitCreateEntry", permitCreate, setting.isPermitCreateEntry(), Setting::setPermitCreateEntry);
        final Select<IpSupport> ipType = select(IpSupport.values(), IpSupport::getFriendlyName);
        bind(idUser, "ipTypeVerify", ipType, setting.getIpTypeVerify(), Setting::setIpTypeVerify);

        form.add(rules.createRuleGuideLine(), rules.createBoldSpan(context.translate("settingTitlePartRegister")),
                new CheckboxRow(context.translate("settingCreateEntry"), context.translate("settingCreateEntryHelp"), permitCreate),
                new SelectRow<>(context.translate("settingDefaultIpUpdate"), context.translate("settingDefaultIpUpdateHelp"), ipType));

        body.add(form);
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

    private static TextField readOnly(String placeholder) {
        final TextField field = new TextField();
        field.setWidthFull();
        field.setReadOnly(true);
        field.setValue(placeholder);
        return field;
    }

    /** Les fournisseurs peuvent mettre plusieurs secondes à répondre : la page n'attend pas. */
    private void fetchPublicIp(String idUser, TextField ipV4, TextField ipV6) {
        final UI ui = UI.getCurrent();
        if (ui == null) return;
        // un fil virtuel par recherche : un exécuteur créé à chaque affichage n'était jamais fermé
        Thread.ofVirtual().name("public-ip-lookup").start(() -> {
            final ServiceUtil lookup = new ServiceUtil();
            final String v4 = lookup.fetchPublicIp(idUser, true);
            final String v6 = lookup.fetchPublicIp(idUser, false);
            try {
                ui.access(() -> {
                    ipV4.setValue(v4 != null ? v4 : context.translate("settingNoIPv4"));
                    ipV6.setValue(v6 != null ? v6 : context.translate("settingNoIPv6"));
                });
            } catch (UIDetachedException closed) {
                // la page a été quittée avant la réponse des fournisseurs : rien à afficher
            }
        });
    }
}
