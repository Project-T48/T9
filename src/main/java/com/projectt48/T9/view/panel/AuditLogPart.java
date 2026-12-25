/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T9.configstore.AuditEntry;
import com.projectt48.T9.configstore.AuditTrail;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Le journal d'audit, jour par jour, du plus récent au plus ancien.
 */
public final class AuditLogPart extends Composite<VerticalLayout> {

    public AuditLogPart(PanelContext context) {
        getContent().setPadding(false);
        final FormComponent form = new FormComponent(LabelPosition.ASIDE);
        form.add(new Rules().createTitle(context.translate("CsAuditTitle")));
        getContent().add(form);

        final AuditTrail audit = context.store().audit();
        final List<LocalDate> days = audit == null ? List.of() : audit.days();
        if (days.isEmpty()) {
            form.add(EmptyState.builder(context.translate("CsAuditEmpty")).compact(true).build());
            return;
        }

        final GridTable<AuditEntry> grid = new GridTable<>();
        grid.addDynamicColumn(context.translate("CsColDate"), entry -> PanelContext.formatTime(entry.timestamp()));
        grid.addDynamicColumn(context.translate("CsColActor"), AuditEntry::actor);
        grid.addDynamicColumn(context.translate("CsColAction"), AuditEntry::action);
        grid.addDynamicColumn(context.translate("CsColTarget"), AuditEntry::target);
        grid.addDynamicColumn(context.translate("CsColDetails"), AuditEntry::details);

        final Select<LocalDate> day = new Select<>();
        day.setItems(days);
        day.setItemLabelGenerator(LocalDate::toString);
        day.addValueChangeListener(event -> {
            final List<AuditEntry> entries = new ArrayList<>(event.getValue() == null ? List.of() : audit.read(event.getValue()));
            Collections.reverse(entries);
            grid.setItems(entries);
        });

        form.add(new SelectRow<>(context.translate("CsAuditDay"), context.translate("CsAuditDayHelp"), day), grid);
        day.setValue(days.getFirst());
    }
}
