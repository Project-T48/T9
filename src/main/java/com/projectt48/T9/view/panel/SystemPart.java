/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.feedback.Callout;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Le processus : machine virtuelle, mémoire, fils, répertoires du socle, supervision — et les gestes
 * qui le concernent, redéploiement et redémarrage.
 */
public final class SystemPart extends Composite<VerticalLayout> {

    private static final long MB = 1024L * 1024L;

    private final PanelContext context;
    private final Rules rules = new Rules();
    private final FormComponent form = new FormComponent();

    public SystemPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        final MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        form.add(rules.createTitle(context.translate("CsSystemTitle")));
        final SpecSheet facts = new SpecSheet()
                .add(context.translate("CsSystemJava"), System.getProperty("java.version") + " — " + System.getProperty("java.vendor"))
                .add(context.translate("CsSystemOs"), System.getProperty("os.name") + " " + System.getProperty("os.version") + " (" + System.getProperty("os.arch") + ")")
                .add(context.translate("CsSystemPid"), String.valueOf(ProcessHandle.current().pid()))
                .add(context.translate("CsSystemUptime"), uptime(Duration.ofMillis(ManagementFactory.getRuntimeMXBean().getUptime())))
                .add(context.translate("CsSystemHeap"), heap.getUsed() / MB + " / " + (heap.getMax() < 0 ? "—" : heap.getMax() / MB) + " " + context.translate("CsSystemMegabytes"))
                .add(context.translate("CsSystemThreads"), String.valueOf(ManagementFactory.getThreadMXBean().getThreadCount()))
                .add(context.translate("CsSystemProcessors"), String.valueOf(Runtime.getRuntime().availableProcessors()))
                .add(context.translate("CsSystemSupervised"), context.translate(context.restart().isSupervised() ? "CsYes" : "CsNo"))
                .add(context.translate("CsSystemConfigRoot"), context.store().root().toString())
                .add(context.translate("CsSystemSnapshotRoot"), context.snapshots().directory().toString());
        if (context.store().audit() != null) facts.add(context.translate("CsSystemAuditRoot"), context.store().audit().directory().toString());
        // un chemin n'a pas d'espace où passer à la ligne
        facts.getStyle().set("overflow-wrap", "anywhere");
        form.add(facts);

        form.add(rules.createRuleGuideLine());
        // Les gestes sur le processus, côte à côte ; sans supervision, le redémarrage ne se fait pas d'ici.
        final List<Component> actions = new ArrayList<>();
        context.redeployAction().ifPresent(redeploy -> actions.add(PanelDialogs.action(context.translate("CsRedeploy"),
                ButtonClass.buttonBlue, () -> PanelDialogs.confirm(context, context.translate("CsRedeploy"),
                        context.translate("CsRedeployConfirm"), () -> {
                            redeploy.run();
                            context.audit("app.redeploy", "process", "console");
                            PanelDialogs.notify(context.translate("CsRedeployed"), true);
                        }))));
        if (context.restart().isSupervised()) {
            actions.add(PanelDialogs.action(context.translate("CsRestart"), ButtonClass.buttonRed, context::confirmRestart));
        }
        if (!actions.isEmpty()) {
            form.createMultiColumnRow(actions.toArray(Component[]::new));
        }
        if (!context.restart().isSupervised()) {
            form.add(Callout.builder(Tone.INFO, context.translate("CsBannerNotSupervised")).build());
        }
        getContent().add(form);
    }

    private String uptime(Duration duration) {
        return duration.toDays() + " " + context.translate("CsSystemDays") + " " + String.format("%02d:%02d:%02d",
                duration.toHoursPart(), duration.toMinutesPart(), duration.toSecondsPart());
    }
}
