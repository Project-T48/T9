package com.projectt48.T9.view.admin;

import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.records.PublicAddress;
import com.projectt48.T9.service.HistoryService;
import com.projectt48.T9.view.ddns.T9EntryChanges;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

/**
 * Quand l'adresse a changé, et si les domaines ont suivi : les adresses publiques successives de la
 * machine, puis ce qui est arrivé aux entrées DNS de tous les comptes. T9 les garde un an.
 */
public final class T9HistoryPart extends Composite<VerticalLayout> {

    public T9HistoryPart(PanelContext context) {
        getContent().setPadding(false);

        final GridTable<PublicAddress> addresses = context.table();
        addresses.addDynamicColumn(context.translate("T9PanelHistoryFamily"), address -> context.label(address.family()));
        addresses.addDynamicColumn(context.translate("T9PanelOverviewAddress"), PublicAddress::address, "260px");
        addresses.addDynamicColumn(context.translate("T9PanelHistorySince"), address -> PanelContext.formatTime(address.since()));
        addresses.addDynamicColumn(context.translate("T9PanelHistoryLastSeen"), address -> PanelContext.formatTime(address.lastSeen()));
        addresses.setSearchable(true);
        addresses.setEmptyState(EmptyState.builder(context.translate("T9PanelHistoryAddressesEmpty")).compact(true).build());

        final GridTable<EntryChange> changes = T9EntryChanges.table(context, true);

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("T9PanelHistoryAddresses")), addresses,
                rules.createRuleGuideLine(),
                rules.createTitle(context.translate("T9PanelHistoryEntries")), changes);
        getContent().add(form);

        context.attempt(() -> {
            addresses.setItems(HistoryService.addresses());
            changes.setItems(HistoryService.changes(T9EntryChanges.SHOWN));
        });
    }
}
