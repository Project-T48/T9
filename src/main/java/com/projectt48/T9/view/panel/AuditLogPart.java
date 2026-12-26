/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T9.configstore.ApplyMode;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le journal d'audit, jour par jour, du plus récent au plus ancien.
 */
public final class AuditLogPart extends Composite<VerticalLayout> {

    private static final Pattern REVISION = Pattern.compile("^(r\\d+) (HOT|RESTART|REDEPLOY)\\b");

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

        final GridTable<AuditEntry> grid = context.table();
        grid.setSearchable(true).setPageSize(25);
        grid.addDynamicColumn(context.translate("CsColDate"), entry -> PanelContext.formatTime(entry.timestamp()));
        grid.addDynamicColumn(context.translate("CsColActor"), entry -> context.name(entry.actor()));
        grid.addDynamicColumn(context.translate("CsColAction"), entry -> context.translateOr("Audit_" + entry.action(), entry.action()));
        grid.addDynamicColumn(context.translate("CsColTarget"), entry -> context.name(entry.target()));
        grid.addDynamicColumn(context.translate("CsColDetails"), entry -> details(context, entry.details()));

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

    /** « r3 RESTART — … », comme le socle l'écrit, avec le mode dans la langue de la session. */
    private static String details(PanelContext context, String details) {
        final Matcher revision = REVISION.matcher(details);
        return revision.find()
                ? revision.group(1) + " — " + context.label(ApplyMode.valueOf(revision.group(2))) + details.substring(revision.end())
                : details;
    }
}
