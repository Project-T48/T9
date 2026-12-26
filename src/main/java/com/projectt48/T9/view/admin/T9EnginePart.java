package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.records.DdnsEngineSetting;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.service.UpdateService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.IntegerFieldRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static com.projectt48.T9.service.UpdateService.getInstanceUpdateService;

/**
 * Le moteur DDNS : état, horloge de chaque utilisateur suivi, démarrage, arrêt, mise à jour
 * immédiate, et les seuils de l'horloge (section {@code ddnsEngine}, à chaud).
 */
public final class T9EnginePart extends Composite<VerticalLayout> {

    private record Clock(String idUser, long remaining, long cycle) {
    }

    private final PanelContext context;
    private final Span status = new Span();
    private final GridTable<Clock> grid;
    private final IntegerField preparing = new IntegerField();
    private final IntegerField freeze = new IntegerField();

    public T9EnginePart(PanelContext context) {
        this.context = context;
        this.grid = context.table();
        getContent().setPadding(false);

        grid.addComponentColumn(context.translate("T9PanelColUser"), clock -> T9Names.userLabel(clock.idUser()));
        grid.addDynamicColumn(context.translate("T9PanelColRemaining"), clock -> duration(clock.remaining()));
        grid.addDynamicColumn(context.translate("T9PanelColCycle"), clock -> duration(clock.cycle()));
        grid.setEmptyState(EmptyState.builder(context.translate("T9PanelEngineEmpty")).compact(true).build());

        final DdnsEngineSetting setting = context.store().active(T9ConfigStore.DDNS_ENGINE);
        preparing.setMin(1);
        preparing.setMax(3600);
        preparing.setValue(setting.preparingSeconds());
        freeze.setMin(1);
        freeze.setMax(3600);
        freeze.setValue(setting.freezeSeconds());

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("T9PanelEngineTitle")), status);
        form.createMultiColumnRow(
                PanelDialogs.action(context.translate("T9PanelEngineStart"), ButtonClass.buttonGreen, this::start),
                PanelDialogs.action(context.translate("T9PanelEngineStop"), ButtonClass.buttonRed, () ->
                        PanelDialogs.confirm(context, context.translate("T9PanelEngineStop"), context.translate("T9PanelEngineStopConfirm"), this::stop)),
                PanelDialogs.action(context.translate("T9PanelEngineForce"), ButtonClass.buttonBlue, this::force),
                PanelDialogs.action(context.translate("CsRefresh"), ButtonClass.buttonGrey, this::refresh));
        form.add(grid,
                rules.createRuleGuideLine(),
                new IntegerFieldRow(context.translate("T9PanelPreparing"), context.translate("T9PanelPreparingHelp"), preparing).setLabelPosition(LabelPosition.ASIDE),
                new IntegerFieldRow(context.translate("T9PanelFreeze"), context.translate("T9PanelFreezeHelp"), freeze).setLabelPosition(LabelPosition.ASIDE),
                new ButtonRow(ButtonClass.buttonGreen, new Button(context.translate("T9PanelSaveNow"), event -> save())));
        getContent().add(form);
        refresh();
    }

    private void refresh() {
        final UpdateService engine = getInstanceUpdateService();
        status.setText(context.line("T9PanelEngineStatus", context.label(engine.getStatus())));
        final Map<String, Long> cycles = engine.cycleSeconds();
        final List<Clock> clocks = engine.remainingSeconds().entrySet().stream()
                .map(entry -> new Clock(entry.getKey(), entry.getValue(), cycles.getOrDefault(entry.getKey(), 0L)))
                .sorted(Comparator.comparingLong(Clock::remaining))
                .toList();
        grid.setItems(clocks);
    }

    private void start() {
        context.attempt(() -> {
            getInstanceUpdateService().startForEnabledUsers();
            context.audit("ddns.start", "engine", "console");
            PanelDialogs.notify(context.translate("T9PanelEngineStarted"), true);
            refresh();
        });
    }

    private void stop() {
        getInstanceUpdateService().stop();
        context.audit("ddns.stop", "engine", "console");
        PanelDialogs.notify(context.translate("T9PanelEngineStoppedNotice"), true);
        refresh();
    }

    private void force() {
        context.attempt(() -> {
            getInstanceUpdateService().forceImmediateUpdate();
            context.audit("ddns.force", "engine", "console");
            PanelDialogs.notify(context.translate("T9PanelEngineForced"), true);
            refresh();
        });
    }

    private void save() {
        if (preparing.isEmpty() || freeze.isEmpty()) return;
        context.attempt(() -> {
            context.store().activate(T9ConfigStore.DDNS_ENGINE,
                    new DdnsEngineSetting(preparing.getValue(), freeze.getValue()),
                    ApplyMode.HOT, context.currentActor(), "console");
            PanelDialogs.notify(context.translate("T9PanelSaved"), true);
        });
    }

    private static String duration(long seconds) {
        final Duration duration = Duration.ofSeconds(Math.max(0, seconds));
        return String.format("%02d:%02d:%02d", duration.toHours(), duration.toMinutesPart(), duration.toSecondsPart());
    }
}
