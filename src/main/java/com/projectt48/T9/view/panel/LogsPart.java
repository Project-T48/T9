/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.logFacility.LogAPI;
import com.projectt48.logFacility.model.LogPayload;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.form.row.TextFieldRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Les journaux logFacility de l'application : un canal, une période, un niveau minimal, un mot-clé. L'écran
 * montre les {@value #MAX_ENTRIES} entrées les plus récentes, l'export les remet toutes.
 */
public final class LogsPart extends Composite<VerticalLayout> {

    private static final int MAX_ENTRIES = 500;
    private static final String ALL = "ALL";

    private final PanelContext context;
    private final Select<String> channel = new Select<>();
    private final Select<PanelPeriod> period = new Select<>();
    private final Select<String> level = new Select<>();
    private final TextField keyword = new TextField();
    private final GridTable<LogPayload> grid;
    // lu par le téléchargement, hors du fil de l'écran
    private volatile List<LogPayload> found = List.of();

    public LogsPart(PanelContext context) {
        this.context = context;
        this.grid = context.table();
        grid.setPageSize(25);
        getContent().setPadding(false);

        channel.setItems(context.logChannels());
        if (!context.logChannels().isEmpty()) channel.setValue(context.logChannels().getFirst());
        period.setItems(PanelPeriod.values());
        period.setItemLabelGenerator(context::label);
        period.setValue(PanelPeriod.ALL);
        level.setItems(ALL, Level.INFO.getName(), Level.WARNING.getName(), Level.SEVERE.getName());
        level.setItemLabelGenerator(this::levelText);
        level.setValue(Level.WARNING.getName());

        grid.addDynamicColumn(context.translate("CsColDate"), LogsPart::date);
        grid.addComponentColumn(context.translate("CsColLevel"),
                payload -> new StatusBadge(levelText(payload.level()), toneOf(payload.level())));
        grid.addDynamicColumn(context.translate("CsColClass"), LogPayload::className);
        grid.addDynamicColumn(context.translate("CsColMessage"), LogPayload::message);
        grid.setEmptyState(EmptyState.builder(context.translate("CsLogsEmpty")).compact(true).build());

        final Button refresh = new Button(context.translate("CsRefresh"), event -> refresh());
        final FormComponent form = new FormComponent(LabelPosition.ASIDE);
        form.add(new Rules().createTitle(context.translate("CsLogsTitle")));
        // un seul canal : rien à choisir
        if (context.logChannels().size() > 1) {
            form.add(new SelectRow<>(context.translate("CsLogsChannel"), context.translate("CsLogsChannelHelp"), channel));
        }
        final List<String> header = Stream.of("CsColDate", "CsColLevel", "CsColClass", "CsColMessage").map(context::translate).toList();
        form.add(new SelectRow<>(context.translate("CsPeriod"), context.translate("CsLogsPeriodHelp").formatted(MAX_ENTRIES), period),
                new SelectRow<>(context.translate("CsLogsLevel"), context.translate("CsLogsLevelHelp"), level),
                new TextFieldRow(context.translate("CsLogsKeyword"), context.translate("CsLogsKeywordHelp"), keyword),
                new ButtonRow(ButtonClass.buttonBlue, refresh),
                PanelDownload.csv(context, "logs", () -> CsvText.of(header, found.stream().map(LogsPart::cells).toList())),
                grid);
        getContent().add(form);
        refresh();
    }

    private void refresh() {
        context.attempt(() -> {
            if (channel.isEmpty()) {
                found = List.of();
                grid.setItems(found);
                return;
            }
            final Level minimum = ALL.equals(level.getValue()) ? null : Level.parse(level.getValue());
            final String word = keyword.getValue() == null || keyword.getValue().isBlank() ? null : keyword.getValue().trim();
            final List<LogPayload> read = LogAPI.getLogs(channel.getValue(), minimum, word);
            final LocalDate today = LocalDate.now();
            final List<LogPayload> logs = new ArrayList<>(read == null ? List.of() : read);
            logs.removeIf(payload -> !period.getValue().includes(day(payload).orElse(today), today));
            Collections.reverse(logs);
            found = List.copyOf(logs);
            grid.setItems(found.size() > MAX_ENTRIES ? found.subList(0, MAX_ENTRIES) : found);
        });
    }

    private static List<String> cells(LogPayload payload) {
        return Stream.of(date(payload), payload.level(), payload.className(), payload.message()).map(cell -> cell == null ? "" : cell).toList();
    }

    /** L'heure locale, comme partout dans la console : le journal la garde en temps universel. */
    private static String date(LogPayload payload) {
        return instant(payload).map(instant -> PanelContext.formatTime(instant.toEpochMilli())).orElse(payload.timestamp());
    }

    /** Vide pour une date illisible : l'entrée se montre alors quelle que soit la période. */
    private static Optional<LocalDate> day(LogPayload payload) {
        return instant(payload).map(instant -> LocalDate.ofInstant(instant, ZoneId.systemDefault()));
    }

    private static Optional<Instant> instant(LogPayload payload) {
        try {
            return payload.timestamp() == null ? Optional.empty() : Optional.of(Instant.parse(payload.timestamp()));
        } catch (DateTimeParseException odd) {
            return Optional.empty();
        }
    }

    /** Les niveaux que l'écran propose ont un texte ; un autre s'affiche tel quel. */
    private String levelText(String level) {
        if (level == null) return "—";
        return switch (level) {
            case ALL, "INFO", "WARNING", "SEVERE" -> context.translate("Level_" + level);
            default -> level;
        };
    }

    /** Le niveau lu d'un coup d'œil : la couleur répète le mot, elle ne le remplace pas. */
    private static Tone toneOf(String level) {
        if (level == null) return Tone.NEUTRAL;
        return switch (level) {
            case "SEVERE" -> Tone.ERROR;
            case "WARNING" -> Tone.WARNING;
            case "INFO" -> Tone.INFO;
            default -> Tone.NEUTRAL;
        };
    }
}
