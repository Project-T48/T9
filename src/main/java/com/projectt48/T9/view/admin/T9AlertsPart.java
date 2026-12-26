package com.projectt48.T9.view.admin;

import com.projectt48.T9.records.AlertSetting;
import com.projectt48.T9.service.AlertService;
import com.projectt48.T9.service.AlertService.Delivery;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.PasswordFieldRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.PasswordField;

import java.util.List;
import java.util.Optional;

/**
 * Prévenir hors de T9 : l'adresse d'un webhook, un essai, et ce qu'est devenu le dernier envoi.
 *
 * <p>L'adresse enregistrée ne revient jamais au navigateur : elle suffit à écrire à qui la connaît.
 */
public final class T9AlertsPart extends Composite<VerticalLayout> {

    private static final String TARGET = "alert";

    private final PanelContext context;
    private final Span registered = new Span();
    private final Span delivered = new Span();
    private final PasswordField url = new PasswordField();
    private final Button test;
    private final Button remove;

    public T9AlertsPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);
        url.setWidthFull();
        // sans quoi le navigateur propose d'y mettre un mot de passe enregistré
        url.setAutocomplete(com.vaadin.flow.component.textfield.Autocomplete.NEW_PASSWORD);

        test = PanelDialogs.button(context.translate("T9PanelAlertTest"), this::test);
        remove = PanelDialogs.button(context.translate("T9PanelAlertRemove"), () -> PanelDialogs.confirm(context,
                context.translate("T9PanelAlertRemove"), context.translate("T9PanelAlertRemoveConfirm"), this::remove));

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("T9PanelAlerts")),
                rules.createRuleLabelLeft(context.translate("T9PanelAlertHelp")),
                new SpecSheet()
                        .add(context.translate("T9PanelAlertRegistered"), () -> List.of(registered))
                        .add(context.translate("T9PanelAlertLast"), () -> List.of(delivered)),
                new PasswordFieldRow(context.translate("T9PanelAlertUrl"), context.translate("T9PanelAlertUrlHelp"), url)
                        .setLabel(PasswordFieldRow.LABEL_REVEAL, context.translate("T9PanelAlertUrlShow"))
                        .setLabelPosition(LabelPosition.ASIDE),
                new ButtonRow(ButtonClass.buttonGreen, new Button(context.translate("T9PanelSaveNow"), event -> save())));
        form.createMultiColumnRow(new ButtonRow(ButtonClass.buttonBlue, test), new ButtonRow(ButtonClass.buttonRed, remove));
        getContent().add(form);
        refresh();
    }

    private void refresh() {
        context.attempt(() -> {
            final Optional<AlertSetting> setting = AlertService.setting();
            registered.setText(setting.map(AlertSetting::host).orElse(context.translate("T9PanelAlertNone")));
            delivered.setText(AlertService.lastDelivery().map(this::text).orElse("—"));
            test.setEnabled(setting.isPresent());
            remove.setEnabled(setting.isPresent());
        });
    }

    private String text(Delivery delivery) {
        return PanelContext.formatTime(delivery.at()) + " — "
                + context.translate(delivery.accepted() ? "T9PanelAlertAccepted" : "T9PanelAlertRefused") + " (" + delivery.detail() + ")";
    }

    private void save() {
        final String address = url.getValue().trim();
        if (!AlertService.isValid(address)) {
            PanelDialogs.notify(context.translate("T9PanelAlertInvalid"), false);
            return;
        }
        context.attempt(() -> {
            // les messages partiront dans la langue de qui les a demandés
            final AlertSetting setting = new AlertSetting(address, UI.getCurrent().getLocale().toLanguageTag());
            AlertService.save(setting);
            context.audit("alert.save", TARGET, setting.host());
            url.clear();
            PanelDialogs.notify(context.translate("T9PanelSaved"), true);
            refresh();
        });
    }

    private void test() {
        context.attempt(() -> {
            final UI ui = UI.getCurrent();
            test.setEnabled(false);
            AlertService.test(delivery -> {
                try {
                    ui.access(() -> {
                        PanelDialogs.notify(text(delivery), delivery.accepted());
                        refresh();
                    });
                } catch (UIDetachedException closed) {
                    // la page a été quittée avant la réponse
                }
            });
            context.audit("alert.test", TARGET, "console");
        });
    }

    private void remove() {
        AlertService.remove();
        context.audit("alert.remove", TARGET, "console");
        PanelDialogs.notify(context.translate("T9PanelAlertRemoved"), true);
        refresh();
    }
}
