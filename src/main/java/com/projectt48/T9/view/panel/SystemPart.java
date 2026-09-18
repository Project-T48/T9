/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.vaadinUi.vaadinComposant.formcomposant.ButtonClass;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.FormComposant;
import com.projectt48.vaadinUi.vaadinComposant.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.time.Duration;

/**
 * Le processus : machine virtuelle, mémoire, fils, répertoires du socle, supervision — et les gestes
 * qui le concernent, redéploiement et redémarrage.
 */
public final class SystemPart extends Composite<VerticalLayout> {

    private static final long MB = 1024L * 1024L;

    private final PanelContext context;
    private final Rules rules = new Rules();
    private final FormComposant form = new FormComposant();

    public SystemPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        final MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        form.add(rules.createTitle(context.translate("CsSystemTitle")));
        line("CsSystemJava", System.getProperty("java.version") + " — " + System.getProperty("java.vendor"));
        line("CsSystemOs", System.getProperty("os.name") + " " + System.getProperty("os.version") + " (" + System.getProperty("os.arch") + ")");
        line("CsSystemPid", ProcessHandle.current().pid());
        line("CsSystemUptime", uptime(Duration.ofMillis(ManagementFactory.getRuntimeMXBean().getUptime())));
        line("CsSystemHeap", heap.getUsed() / MB + " / " + (heap.getMax() < 0 ? "—" : heap.getMax() / MB) + " MB");
        line("CsSystemThreads", ManagementFactory.getThreadMXBean().getThreadCount());
        line("CsSystemProcessors", Runtime.getRuntime().availableProcessors());
        line("CsSystemConfigRoot", context.store().root());
        if (context.store().audit() != null) line("CsSystemAuditRoot", context.store().audit().directory());
        line("CsSystemSnapshotRoot", context.snapshots().directory());
        line("CsSystemSupervised", context.translate(context.restart().isSupervised() ? "CsYes" : "CsNo"));

        final HorizontalLayout actions = new HorizontalLayout();
        context.redeployAction().ifPresent(redeploy -> actions.add(PanelDialogs.button(context.translate("CsRedeploy"),
                ButtonClass.buttonBlue, () -> PanelDialogs.confirm(context, context.translate("CsRedeploy"),
                        context.translate("CsRedeployConfirm"), () -> {
                            redeploy.run();
                            context.audit("app.redeploy", "process", "console");
                            PanelDialogs.notify(context.translate("CsRedeployed"), true);
                        }))));
        if (context.restart().isSupervised()) {
            actions.add(PanelDialogs.button(context.translate("CsRestart"), ButtonClass.buttonRed, context::confirmRestart));
        } else {
            actions.add(new Span(context.translate("CsBannerNotSupervised")));
        }
        form.add(rules.createRuleGuideLine(), actions);
        getContent().add(form);
    }

    private void line(String key, Object value) {
        form.add(rules.createRuleLabelLeft(context.translate(key)), rules.createBoldSpan(String.valueOf(value)));
    }

    private static String uptime(Duration duration) {
        return duration.toDays() + " j " + String.format("%02d:%02d:%02d",
                duration.toHoursPart(), duration.toMinutesPart(), duration.toSecondsPart());
    }
}
