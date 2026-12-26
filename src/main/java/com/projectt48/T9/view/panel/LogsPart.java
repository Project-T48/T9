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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;

/**
 * Les journaux logFacility de l'application : un canal, un niveau minimal, un mot-clé ; les
 * {@value #MAX_ENTRIES} entrées les plus récentes.
 */
public final class LogsPart extends Composite<VerticalLayout> {

    private static final int MAX_ENTRIES = 500;
    private static final String ALL = "ALL";

    private final PanelContext context;
    private final Select<String> channel = new Select<>();
    private final Select<String> level = new Select<>();
    private final TextField keyword = new TextField();
    private final GridTable<LogPayload> grid;

    public LogsPart(PanelContext context) {
        this.context = context;
        this.grid = context.table();
        grid.setPageSize(25);
        getContent().setPadding(false);

        channel.setItems(context.logChannels());
        if (!context.logChannels().isEmpty()) channel.setValue(context.logChannels().getFirst());
        level.setItems(ALL, Level.INFO.getName(), Level.WARNING.getName(), Level.SEVERE.getName());
        level.setItemLabelGenerator(this::levelText);
        level.setValue(Level.WARNING.getName());

        grid.addDynamicColumn(context.translate("CsColDate"), LogPayload::timestamp);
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
        form.add(new SelectRow<>(context.translate("CsLogsLevel"), context.translate("CsLogsLevelHelp"), level),
                new TextFieldRow(context.translate("CsLogsKeyword"), context.translate("CsLogsKeywordHelp"), keyword),
                new ButtonRow(ButtonClass.buttonBlue, refresh),
                grid);
        getContent().add(form);
        refresh();
    }

    private void refresh() {
        context.attempt(() -> {
            if (channel.isEmpty()) {
                grid.setItems(List.of());
                return;
            }
            final Level minimum = ALL.equals(level.getValue()) ? null : Level.parse(level.getValue());
            final String word = keyword.getValue() == null || keyword.getValue().isBlank() ? null : keyword.getValue().trim();
            final List<LogPayload> read = LogAPI.getLogs(channel.getValue(), minimum, word);
            final List<LogPayload> logs = new ArrayList<>(read == null ? List.of() : read);
            Collections.reverse(logs);
            grid.setItems(logs.size() > MAX_ENTRIES ? logs.subList(0, MAX_ENTRIES) : logs);
        });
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
