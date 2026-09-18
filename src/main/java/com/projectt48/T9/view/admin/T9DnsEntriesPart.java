package com.projectt48.T9.view.admin;

import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.ButtonClass;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.FormComposant;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.row.SelectRow;
import com.projectt48.vaadinUi.vaadinComposant.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.List;

import static com.projectt48.T9.service.DnsConfigurationService.getAllConfigurationDNS;
import static com.projectt48.T9.service.DnsConfigurationService.getAllIdConf;
import static com.projectt48.T9.service.UpdateService.getInstanceUpdateService;

/**
 * Les entrées DNS d'un utilisateur, domaine par domaine : suivi, type d'adresse, état de
 * synchronisation, et mise à jour immédiate. Reprend la grille de l'ancien écran d'enregistrement.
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

        final FormComposant form = new FormComposant();
        form.add(new Rules().createTitle(context.translate("T9PanelDns")),
                new SelectRow<>(context.translate("T9PanelUser"), context.translate("T9PanelUserHelp"), user, true),
                new SelectRow<>(context.translate("T9PanelDomain"), context.translate("T9PanelDomainHelp"), domain, true),
                new HorizontalLayout(
                        PanelDialogs.button(context.translate("CsRefresh"), ButtonClass.buttonGrey, this::refresh),
                        PanelDialogs.button(context.translate("T9PanelEngineForce"), ButtonClass.buttonBlue, () -> context.attempt(() -> {
                            getInstanceUpdateService().forceImmediateUpdate();
                            context.audit("ddns.force", "engine", "console");
                            PanelDialogs.notify(context.translate("T9PanelEngineForced"), true);
                        }))),
                gridHolder);
        getContent().add(form);

        final List<String> users = T9UserSelect.users(context);
        user.setItems(users);
        if (!users.isEmpty()) user.setValue(users.getFirst());
    }

    private void refresh() {
        gridHolder.removeAll();
        if (user.isEmpty() || domain.isEmpty()) return;
        context.attempt(() -> gridHolder.add(new T9DnsGrid(context, user.getValue(), domain.getValue())));
    }

    private String domainLabel(String idConf) {
        final DnsList list = user.isEmpty() ? null : getAllConfigurationDNS(user.getValue(), idConf);
        return (list == null || list.getNameDomain().isEmpty() ? idConf : list.getNameDomain()) + " (" + idConf + ")";
    }
}
