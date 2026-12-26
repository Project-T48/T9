package com.projectt48.T9.view.admin;

import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.List;

import static com.projectt48.T9.service.DnsConfigurationService.getAllConfigurationDNS;
import static com.projectt48.T9.service.DnsConfigurationService.getAllIdConf;

/**
 * Les entrées DNS d'un utilisateur, domaine par domaine : suivi, type d'adresse, état de
 * synchronisation, et mise à jour du seul domaine affiché. Tous les mettre à jour est un geste du moteur,
 * sur sa page.
 */
public final class T9DnsEntriesPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final Select<String> user = new Select<>();
    private final Select<String> domain = new Select<>();
    private final Div gridHolder = new Div();

    public T9DnsEntriesPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);
        gridHolder.setWidthFull();

        user.addValueChangeListener(event -> {
            final List<String> confs = event.getValue() == null ? List.of() : getAllIdConf(event.getValue());
            domain.setItems(confs);
            if (confs.isEmpty()) gridHolder.removeAll();
            else domain.setValue(confs.getFirst());
        });
        domain.setItemLabelGenerator(this::domainLabel);
        domain.addValueChangeListener(event -> refresh());

        final FormComponent form = new FormComponent();
        form.add(new Rules().createTitle(context.translate("T9PanelDns")),
                new SelectRow<>(context.translate("T9PanelUser"), context.translate("T9PanelUserHelp"), user).setLabelPosition(LabelPosition.ASIDE),
                new SelectRow<>(context.translate("T9PanelDomain"), context.translate("T9PanelDomainHelp"), domain).setLabelPosition(LabelPosition.ASIDE));
        form.add(gridHolder);
        getContent().add(form);

        T9Names.fill(context, user);
    }

    private void refresh() {
        gridHolder.removeAll();
        if (user.isEmpty() || domain.isEmpty()) return;
        context.attempt(() -> gridHolder.add(new T9DnsGrid(context, user.getValue(), domain.getValue())));
    }

    private String domainLabel(String idConf) {
        final DnsList list = user.isEmpty() ? null : getAllConfigurationDNS(user.getValue(), idConf);
        return list == null || list.getNameDomain().isEmpty() ? idConf : list.getNameDomain();
    }
}
