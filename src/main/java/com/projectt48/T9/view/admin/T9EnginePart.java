package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.interfaces.UpdateServiceListener;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.Countdown;
import com.projectt48.T9.records.DdnsEngineSetting;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.ddns.T9Names;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.IntegerFieldRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.projectt48.T9.service.UpdateService.getInstanceUpdateService;

/**
 * Le moteur DDNS, suivi en direct : état, horloge de chaque utilisateur, dernière entrée traitée ;
 * démarrage, arrêt, mise à jour immédiate, et les seuils de l'horloge (section {@code ddnsEngine}, à
 * chaud).
 */
public final class T9EnginePart extends Composite<VerticalLayout> implements UpdateServiceListener {

    /** Une ligne du tableau : la même tant que c'est le même utilisateur, l'heure qui passe ne la remplace pas. */
    private record Clock(String idUser, long remaining, long cycle) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Clock clock && idUser.equals(clock.idUser);
        }

        @Override
        public int hashCode() {
            return idUser.hashCode();
        }
    }

    private final PanelContext context;
    private final StatusBadge status = new StatusBadge("—", Tone.NEUTRAL);
    private final Span lastEntry = new Span("—");
    private final Button start;
    private final Button stop;
    private final Button force;
    private final GridTable<Clock> grid;
    private final IntegerField preparing = new IntegerField();
    private final IntegerField freeze = new IntegerField();

    public T9EnginePart(PanelContext context) {
        this.context = context;
        this.grid = context.table();
        getContent().setPadding(false);

        T9Names.userColumn(context, grid, Clock::idUser);
        grid.addDynamicColumn(context.translate("T9PanelColRemaining"), clock -> PanelContext.formatDuration(clock.remaining()));
        grid.addDynamicColumn(context.translate("T9PanelColCycle"), clock -> PanelContext.formatDuration(clock.cycle()));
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
        start = PanelDialogs.button(context.translate("T9PanelEngineStart"), this::start);
        stop = PanelDialogs.button(context.translate("T9PanelEngineStop"), () ->
                PanelDialogs.confirm(context, context.translate("T9PanelEngineStop"), context.translate("T9PanelEngineStopConfirm"), this::stop));
        force = PanelDialogs.button(context.translate("T9PanelEngineForce"), this::force);
        form.add(rules.createTitle(context.translate("T9PanelEngineTitle")), new SpecSheet()
                .add(context.translate("T9PanelEngineStatus"), () -> List.of(status))
                .add(context.translate("T9PanelEngineLastEntry"), () -> List.of(lastEntry)));
        form.createMultiColumnRow(new ButtonRow(ButtonClass.buttonGreen, start),
                new ButtonRow(ButtonClass.buttonRed, stop),
                new ButtonRow(ButtonClass.buttonBlue, force));
        form.add(grid,
                rules.createRuleGuideLine(),
                new IntegerFieldRow(context.translate("T9PanelPreparing"), context.translate("T9PanelPreparingHelp"), preparing).setLabelPosition(LabelPosition.ASIDE),
                new IntegerFieldRow(context.translate("T9PanelFreeze"), context.translate("T9PanelFreezeHelp"), freeze).setLabelPosition(LabelPosition.ASIDE),
                new ButtonRow(ButtonClass.buttonGreen, new Button(context.translate("T9PanelSaveNow"), event -> save())));
        getContent().add(form);
    }

    // ---------------------------------------------------------------- suivi du moteur

    @Override
    public void onStatusChanged(SyncState newStatus) {
        follow(() -> {
            status.setText(context.label(newStatus)).setTone(switch (newStatus) {
                case STOPPED -> Tone.WARNING;
                case IDLE -> Tone.SUCCESS;
                default -> Tone.INFO;
            });
            start.setEnabled(newStatus == SyncState.STOPPED);
            stop.setEnabled(newStatus != SyncState.STOPPED);
            force.setEnabled(newStatus == SyncState.IDLE || newStatus == SyncState.PREPARING);
        });
    }

    @Override
    public void onCountdownTick(Countdown snapshot) {
        final Map<String, Long> cycles = getInstanceUpdateService().cycleSeconds();
        final Set<Clock> clocks = snapshot.remainingSeconds().entrySet().stream()
                .map(entry -> new Clock(entry.getKey(), entry.getValue(), cycles.getOrDefault(entry.getKey(), 0L)))
                .collect(Collectors.toSet());
        follow(() -> {
            // remplacer toutes les lignes ramènerait à la première page, chaque seconde
            if (clocks.equals(Set.copyOf(grid.getItems()))) {
                clocks.forEach(grid::update);
            } else {
                grid.setItems(clocks.stream()
                        .sorted(Comparator.comparing(clock -> T9Names.user(clock.idUser()), String.CASE_INSENSITIVE_ORDER))
                        .toList());
            }
        });
    }

    @Override
    public void onItemProcessed(String idDomain, DnsEntry item) {
        final SyncState state = item.getInternalData().getSyncState();
        follow(() -> lastEntry.setText(item.getSubDomainName() + " — " + context.label(state)));
    }

    /** Le moteur appelle depuis son propre fil, sans session : traduire et toucher à l'écran se fait ici, sinon l'écran est désabonné. */
    private void follow(Runnable change) {
        getUI().ifPresent(ui -> ui.access(change::run));
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        getInstanceUpdateService().addListener(this);
    }

    @Override
    protected void onDetach(DetachEvent event) {
        getInstanceUpdateService().removeListener(this);
        super.onDetach(event);
    }

    // ---------------------------------------------------------------- gestes

    private void start() {
        context.attempt(() -> {
            getInstanceUpdateService().startForEnabledUsers();
            context.audit("ddns.start", "engine", "console");
            PanelDialogs.notify(context.translate("T9PanelEngineStarted"), true);
        });
    }

    private void stop() {
        getInstanceUpdateService().stop();
        context.audit("ddns.stop", "engine", "console");
        PanelDialogs.notify(context.translate("T9PanelEngineStoppedNotice"), true);
    }

    private void force() {
        context.attempt(() -> {
            getInstanceUpdateService().forceImmediateUpdate();
            context.audit("ddns.force", "engine", "console");
            PanelDialogs.notify(context.translate("T9PanelEngineForced"), true);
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
}
