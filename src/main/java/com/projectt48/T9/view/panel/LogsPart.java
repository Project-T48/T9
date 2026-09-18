/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.logFacility.LogAPI;
import com.projectt48.logFacility.model.LogPayload;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.ButtonClass;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.FormComposant;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.row.ButtonRow;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.row.SelectRow;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.row.TextFieldRow;
import com.projectt48.vaadinUi.vaadinComposant.gridtable.GridTable;
import com.projectt48.vaadinUi.vaadinComposant.rules.Rules;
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
    private final GridTable<LogPayload> grid = new GridTable<>();

    public LogsPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        channel.setItems(context.logChannels());
        if (!context.logChannels().isEmpty()) channel.setValue(context.logChannels().getFirst());
        level.setItems(ALL, Level.INFO.getName(), Level.WARNING.getName(), Level.SEVERE.getName());
        level.setValue(Level.WARNING.getName());

        grid.addDynamicColumn(context.translate("CsColDate"), LogPayload::timestamp);
        grid.addDynamicColumn(context.translate("CsColLevel"), LogPayload::level);
        grid.addDynamicColumn(context.translate("CsColClass"), LogPayload::className);
        grid.addDynamicColumn(context.translate("CsColMessage"), LogPayload::message);

        final Button refresh = new Button(context.translate("CsRefresh"), event -> refresh());
        final FormComposant form = new FormComposant();
        form.add(new Rules().createTitle(context.translate("CsLogsTitle")),
                new SelectRow<>(context.translate("CsLogsChannel"), context.translate("CsLogsChannelHelp"), channel, true),
                new SelectRow<>(context.translate("CsLogsLevel"), context.translate("CsLogsLevelHelp"), level, true),
                new TextFieldRow(context.translate("CsLogsKeyword"), context.translate("CsLogsKeywordHelp"), keyword, true),
                new ButtonRow(ButtonClass.buttonBlue, refresh, true),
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
}
