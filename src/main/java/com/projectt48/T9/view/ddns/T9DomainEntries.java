package com.projectt48.T9.view.ddns;

import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.projectt48.T9.service.DnsConfigurationService.getAllConfigurationDNS;
import static com.projectt48.T9.service.DnsConfigurationService.getAllIdConf;

/**
 * Les entrées DNS d'un compte, domaine par domaine : suivi, type d'adresse, état de synchronisation, et mise
 * à jour du seul domaine affiché. Tous les mettre à jour est un geste du moteur, dans la console.
 */
public final class T9DomainEntries extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final String idUser;
    private final Div shown = new Div();

    public T9DomainEntries(PanelContext context, String idUser) {
        this.context = context;
        this.idUser = idUser;
        getContent().setPadding(false);
        context.attempt(this::build);
    }

    private void build() {
        final List<String> domains = getAllIdConf(idUser);
        if (domains.isEmpty()) {
            getContent().add(EmptyState.builder(context.translate("T9PanelRegistrarsEmpty")).compact(true).build());
            return;
        }
        // lus d'avance : une base en panne pendant l'affichage de la liste ferait tomber la page
        final Map<String, String> names = new HashMap<>();
        domains.forEach(idConf -> names.put(idConf, name(idConf)));
        final Select<String> domain = new Select<>();
        domain.setItemLabelGenerator(names::get);
        domain.addValueChangeListener(event -> {
            if (event.isFromClient() && event.getValue() != null) keep(event.getValue());
            show(event.getValue());
        });
        domain.setItems(domains);

        shown.setWidthFull();
        final FormComponent form = new FormComponent();
        form.add(new SelectRow<>(context.translate("T9PanelDomain"), context.translate("T9PanelDomainHelp"), domain)
                .setLabelPosition(LabelPosition.ASIDE), shown);
        getContent().add(form);
        context.opening(T9PanelContext.DOMAIN, domains).ifPresent(domain::setValue);
    }

    /** Dans la console, le domaine ne se retrouve qu'avec son compte. */
    private void keep(String idConf) {
        PanelContext.keep(context.forOperators()
                ? Map.of(T9PanelContext.ACCOUNT, idUser, T9PanelContext.DOMAIN, idConf)
                : Map.of(T9PanelContext.DOMAIN, idConf));
    }

    private void show(String idConf) {
        shown.removeAll();
        if (idConf != null) context.attempt(() -> shown.add(new T9DnsGrid(context, idUser, idConf)));
    }

    private String name(String idConf) {
        final DnsList list = getAllConfigurationDNS(idUser, idConf);
        return list == null || list.getNameDomain().isEmpty() ? idConf : list.getNameDomain();
    }
}
