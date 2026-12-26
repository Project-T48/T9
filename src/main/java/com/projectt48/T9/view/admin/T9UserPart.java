package com.projectt48.T9.view.admin;

import com.projectt48.T9.view.ddns.T9DomainEntries;
import com.projectt48.T9.view.ddns.T9DomainList;
import com.projectt48.T9.view.ddns.T9Names;
import com.projectt48.T9.view.ddns.T9SettingsForm;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.function.SerializableFunction;

/**
 * Une page de la console qui montre les données d'un compte à choisir : ses domaines, ses entrées DNS, ses
 * préférences. L'espace du titulaire montre les mêmes composants, sans ce choix.
 */
final class T9UserPart extends Composite<VerticalLayout> {

    private T9UserPart(PanelContext context, String titleKey, SerializableFunction<String, Component> content) {
        getContent().setPadding(false);
        final Div shown = new Div();
        shown.setWidthFull();
        final Select<String> user = new Select<>();
        user.addValueChangeListener(event -> {
            shown.removeAll();
            if (event.getValue() != null) shown.add(content.apply(event.getValue()));
        });

        final FormComponent form = new FormComponent(LabelPosition.ASIDE);
        form.add(new Rules().createTitle(context.translate(titleKey)),
                new SelectRow<>(context.translate("T9PanelUser"), context.translate("T9PanelUserHelp"), user));
        // à côté et non dedans : le contenu a son formulaire, et HTML n'en admet pas un dans un autre
        getContent().add(form, shown);

        T9Names.fill(context, user);
    }

    static T9UserPart domains(PanelContext context) {
        return new T9UserPart(context, "T9PanelRegistrars", idUser -> new T9DomainList(context, idUser));
    }

    static T9UserPart entries(PanelContext context) {
        return new T9UserPart(context, "T9PanelDns", idUser -> new T9DomainEntries(context, idUser));
    }

    static T9UserPart settings(PanelContext context) {
        return new T9UserPart(context, "T9PanelUserSettings", idUser -> new T9SettingsForm(context, idUser));
    }
}
