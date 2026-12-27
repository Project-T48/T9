package com.projectt48.T9.view.ddns;

import com.projectt48.T9.context.I18n;
import com.projectt48.T9.model.CloudflareConf;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.PasswordFieldRow;
import com.projectt48.vaadinUi.components.form.row.TextFieldRow;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

import static com.projectt48.vaadinUi.components.form.ButtonClass.buttonBlue;

/**
 * Les identifiants d'une zone Cloudflare. En création, la zone et le jeton sont saisis ; en
 * modification, la zone est figée et le jeton enregistré n'est jamais renvoyé au navigateur : le champ
 * reste vide, et vide, il conserve le jeton en place.
 */
public final class CloudflareRegisterForm extends Composite<VerticalLayout> {

    private final Binder<CloudflareConf> binder = new Binder<>(CloudflareConf.class);
    private final CloudflareConf model;
    private Consumer<CloudflareConf> submitListener;

    /** Les identifiants d'une zone à lire, avant tout enregistrement, pour le registrar {@code idRegister}. */
    public CloudflareRegisterForm(@NotNull String idRegister) {
        this.model = new CloudflareConf();
        this.model.setIdRegister(idRegister);
        init(false);
    }

    /** Modification d'une configuration existante. */
    public CloudflareRegisterForm(@NotNull CloudflareConf existing) {
        this.model = existing;
        init(true);
    }

    private void init(boolean editing) {
        final TextField zoneIdField = new TextField();
        zoneIdField.setWidthFull();
        zoneIdField.setReadOnly(editing);
        zoneIdField.setRequired(true);

        final PasswordField tokenAuthField = new PasswordField();
        tokenAuthField.setWidthFull();
        // sans cette indication, le navigateur propose de retenir le jeton, ou met ici un mot de passe qu'il connaît
        tokenAuthField.setAutocomplete(Autocomplete.NEW_PASSWORD);

        binder.forField(zoneIdField)
                .asRequired(I18n.translate(I18n.Bundle.general, "formZoneIdRequired"))
                .bind(CloudflareConf::getZoneId, CloudflareConf::setZoneId);
        if (editing) {
            // le jeton enregistré n'est pas lié au champ : il serait envoyé au navigateur, et lisible
            // par le bouton d'affichage du champ mot de passe
            tokenAuthField.setPlaceholder(I18n.translate(I18n.Bundle.general, "formZoneTokenKeep"));
        } else {
            tokenAuthField.setRequired(true);
            binder.forField(tokenAuthField)
                    .asRequired(I18n.translate(I18n.Bundle.general, "formZoneTokenRequired"))
                    .bind(CloudflareConf::getTokenAuth, CloudflareConf::setTokenAuth);
        }
        binder.readBean(model);

        final Button submitButton = new Button(I18n.translate(I18n.Bundle.general, editing ? "formButtonVerifyAndCreateConf" : "formButtonReadZone"), event -> {
            if (!binder.writeBeanIfValid(model)) return;
            if (editing && !tokenAuthField.isEmpty()) model.setTokenAuth(tokenAuthField.getValue().trim());
            if (submitListener != null) submitListener.accept(model);
        });

        final FormComponent form = new FormComponent();
        form.add(new TextFieldRow(I18n.translate(I18n.Bundle.general, "formZoneId"), I18n.translate(I18n.Bundle.general, "formZoneIdHelp"), zoneIdField),
                new PasswordFieldRow(I18n.translate(I18n.Bundle.general, "formZoneToken"), I18n.translate(I18n.Bundle.general, "formZoneTokenHelp"), tokenAuthField)
                        .setLabel(PasswordFieldRow.LABEL_REVEAL, I18n.translate(I18n.Bundle.general, "UiShowPassword")),
                new ButtonRow(buttonBlue, submitButton));
        getContent().add(form);
    }

    public void setFormSubmitListener(Consumer<CloudflareConf> submitListener) {
        this.submitListener = submitListener;
    }
}
