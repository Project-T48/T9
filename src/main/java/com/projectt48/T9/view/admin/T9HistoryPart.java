package com.projectt48.T9.view.admin;

import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.records.PublicAddress;
import com.projectt48.T9.service.HistoryService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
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

    private static final int SHOWN_CHANGES = 500;

    public T9HistoryPart(PanelContext context) {
        getContent().setPadding(false);

        final GridTable<PublicAddress> addresses = context.table();
        addresses.addDynamicColumn(context.translate("T9PanelHistoryFamily"), address -> context.label(address.family()));
        addresses.addDynamicColumn(context.translate("T9PanelOverviewAddress"), PublicAddress::address, "260px");
        addresses.addDynamicColumn(context.translate("T9PanelHistorySince"), address -> PanelContext.formatTime(address.since()));
        addresses.addDynamicColumn(context.translate("T9PanelHistoryLastSeen"), address -> PanelContext.formatTime(address.lastSeen()));
        addresses.setSearchable(true);
        addresses.setEmptyState(EmptyState.builder(context.translate("T9PanelHistoryAddressesEmpty")).compact(true).build());

        final GridTable<EntryChange> changes = context.table();
        changes.addDynamicColumn(context.translate("CsColDate"), change -> PanelContext.formatTime(change.at()));
        T9Names.userColumn(context, changes, EntryChange::idUser);
        changes.addDynamicColumn(context.translate("registerSubDomainName"), EntryChange::name, "160px");
        changes.addComponentColumn(context.translate("registerState"), change -> new StatusBadge(context.label(change.state()),
                change.state() == SyncState.SYNCED ? Tone.SUCCESS : Tone.ERROR), change -> context.label(change.state()));
        changes.addDynamicColumn(context.translate("CsColDetails"), change -> detail(context, change), "260px");
        changes.setSearchable(true);
        changes.setEmptyState(EmptyState.builder(context.translate("T9PanelHistoryEntriesEmpty")).compact(true).build());

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("T9PanelHistoryAddresses")), addresses,
                rules.createRuleGuideLine(),
                rules.createTitle(context.translate("T9PanelHistoryEntries")), changes);
        getContent().add(form);

        context.attempt(() -> {
            addresses.setItems(HistoryService.addresses());
            changes.setItems(HistoryService.changes(SHOWN_CHANGES));
        });
    }

    /** Une entrée revenue à la normale sans qu'une adresse ait changé n'a pas de détail. */
    private static String detail(PanelContext context, EntryChange change) {
        return change.detail() == null || change.detail().isBlank() ? context.translate("T9PanelHistoryRecovered") : change.detail();
    }
}
