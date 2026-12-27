package com.projectt48.T9.view.ddns;

import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.gridtable.GridTable;

/** Le tableau de ce qui est arrivé aux entrées DNS : adresses posées, pannes et retours à la normale. */
public final class T9EntryChanges {

    /** Un écran n'en montre pas plus. */
    public static final int SHOWN = 500;

    private T9EntryChanges() {
    }

    /** @param withUser montre à quel compte est chaque entrée, quand le tableau en réunit plusieurs */
    public static GridTable<EntryChange> table(PanelContext context, boolean withUser) {
        final GridTable<EntryChange> changes = context.table();
        changes.addDynamicColumn(context.translate("CsColDate"), change -> PanelContext.formatTime(change.at()));
        if (withUser) T9Names.userColumn(context, changes, EntryChange::idUser);
        changes.addDynamicColumn(context.translate("registerSubDomainName"), change -> isWholeAccount(change)
                ? context.translate("T9PanelHistoryWholeAccount") : change.name(), "160px");
        changes.addComponentColumn(context.translate("registerState"), change -> new StatusBadge(context.label(change.state()),
                change.state() == SyncState.SYNCED ? Tone.SUCCESS : Tone.ERROR), change -> context.label(change.state()));
        changes.addDynamicColumn(context.translate("CsColDetails"), change -> detail(context, change), "260px");
        changes.setSearchable(true);
        changes.setEmptyState(EmptyState.builder(context.translate("T9PanelHistoryEntriesEmpty")).compact(true).build());
        return changes;
    }

    private static boolean isWholeAccount(EntryChange change) {
        return EntryChange.WHOLE_ACCOUNT.equals(change.name());
    }

    /** Une entrée revenue à la normale sans qu'une adresse ait changé n'a pas de détail. */
    private static String detail(PanelContext context, EntryChange change) {
        if (isWholeAccount(change)) return context.translate("T9PanelHistoryStopped");
        return change.detail() == null || change.detail().isBlank() ? context.translate("T9PanelHistoryRecovered") : change.detail();
    }
}
