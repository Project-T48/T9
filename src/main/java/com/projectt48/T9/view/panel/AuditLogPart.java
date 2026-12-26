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
import com.projectt48.vaadinUi.components.form.row.TextFieldRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Le journal d'audit : une période, une action, un mot-clé, du plus récent au plus ancien. L'export remet
 * ce que les filtres montrent, avec les identifiants que l'écran remplace par des noms.
 */
public final class AuditLogPart extends Composite<VerticalLayout> {

    /** Une entrée telle qu'elle s'affiche : le mot-clé cherche dans ce qui se lit. */
    private record Row(AuditEntry entry, String date, String actor, String action, String target, String details) {
        boolean contains(String word) {
            return Stream.of(date, actor, action, target, details).anyMatch(text -> text.toLowerCase(Locale.ROOT).contains(word));
        }

        List<String> cells() {
            return List.of(date, actor, action, target, details, entry.actor(), entry.action(), entry.target());
        }
    }

    private static final Pattern REVISION = Pattern.compile("^(r\\d+) (HOT|RESTART|REDEPLOY)\\b");

    private final PanelContext context;
    private final AuditTrail audit;
    private final Select<PanelPeriod> period = new Select<>();
    private final Select<String> action = new Select<>();
    private final TextField keyword = new TextField();
    private final GridTable<Row> grid;
    private List<Row> read = List.of();
    // lu par le téléchargement, hors du fil de l'écran
    private volatile List<Row> shown = List.of();

    public AuditLogPart(PanelContext context) {
        this.context = context;
        this.audit = context.store().audit();
        this.grid = context.table();
        getContent().setPadding(false);

        grid.setPageSize(25);
        grid.addDynamicColumn(context.translate("CsColDate"), Row::date);
        grid.addDynamicColumn(context.translate("CsColActor"), Row::actor, "110px");
        grid.addDynamicColumn(context.translate("CsColAction"), Row::action, "220px");
        grid.addDynamicColumn(context.translate("CsColTarget"), Row::target);
        grid.addDynamicColumn(context.translate("CsColDetails"), Row::details, "240px");
        grid.setEmptyState(EmptyState.builder(context.translate("CsAuditEmpty")).compact(true).build());

        period.setItems(PanelPeriod.values());
        period.setItemLabelGenerator(context::label);
        period.setValue(PanelPeriod.WEEK);
        period.addValueChangeListener(event -> read());
        action.setItemLabelGenerator(this::actionText);
        action.setEmptySelectionAllowed(true);
        action.setEmptySelectionCaption(context.translate("CsAuditAllActions"));
        action.addValueChangeListener(event -> show());
        keyword.setClearButtonVisible(true);
        keyword.setValueChangeMode(ValueChangeMode.LAZY);
        keyword.addValueChangeListener(event -> show());

        final List<String> header = Stream.of("CsColDate", "CsColActor", "CsColAction", "CsColTarget", "CsColDetails",
                "CsColActorId", "CsColActionId", "CsColTargetId").map(context::translate).toList();
        final FormComponent form = new FormComponent(LabelPosition.ASIDE);
        form.add(new Rules().createTitle(context.translate("CsAuditTitle")),
                new SelectRow<>(context.translate("CsPeriod"), context.translate("CsAuditPeriodHelp"), period),
                new SelectRow<>(context.translate("CsColAction"), action),
                new TextFieldRow(context.translate("CsLogsKeyword"), context.translate("CsAuditKeywordHelp"), keyword),
                PanelDownload.csv(context, "audit", () -> CsvText.of(header, shown.stream().map(Row::cells).toList())),
                grid);
        getContent().add(form);
        read();
    }

    private void read() {
        final LocalDate today = LocalDate.now();
        final Map<String, String> names = new HashMap<>();
        final List<Row> rows = new ArrayList<>();
        for (LocalDate day : audit == null ? List.<LocalDate>of() : audit.days()) {
            if (!period.getValue().includes(day, today)) continue;
            for (AuditEntry entry : audit.read(day).reversed()) {
                rows.add(new Row(entry, PanelContext.formatTime(entry.timestamp()), names.computeIfAbsent(entry.actor(), context::name),
                        actionText(entry.action()), names.computeIfAbsent(entry.target(), context::name), details(entry.details())));
            }
        }
        read = rows;
        // changer la liste vide le choix ; l'action reste choisie si la période la contient encore
        final String chosen = action.getValue();
        final List<String> actions = rows.stream().map(row -> row.entry().action()).distinct()
                .sorted((one, other) -> actionText(one).compareToIgnoreCase(actionText(other))).toList();
        action.setItems(actions);
        if (chosen != null && actions.contains(chosen)) action.setValue(chosen);
        show();
    }

    private void show() {
        final String word = keyword.getValue().trim().toLowerCase(Locale.ROOT);
        shown = read.stream()
                .filter(row -> action.getValue() == null || Objects.equals(action.getValue(), row.entry().action()))
                .filter(row -> word.isEmpty() || row.contains(word))
                .toList();
        grid.setItems(shown);
    }

    private String actionText(String code) {
        return code == null ? context.translate("CsAuditAllActions") : context.translateOr("Audit_" + code, code);
    }

    /** « r3 RESTART — … », comme le socle l'écrit, avec le mode dans la langue de la session. */
    private String details(String details) {
        final Matcher revision = REVISION.matcher(details);
        return revision.find()
                ? revision.group(1) + " — " + context.label(ApplyMode.valueOf(revision.group(2))) + details.substring(revision.end())
                : details;
    }
}
