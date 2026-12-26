/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T9.configstore.ConfigSection;
import com.projectt48.T9.configstore.ConfigStore;
import com.projectt48.T9.configstore.PromotionResult;
import com.projectt48.T9.configstore.Revision;
import com.projectt48.vaadinUi.components.feedback.Callout;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Les changements en attente du prochain démarrage : valeur active et valeur déposée côte à côte,
 * retrait, application immédiate quand l'application sait se redéployer, redémarrage supervisé.
 */
public final class PendingChangesPart extends Composite<VerticalLayout> {

    private final PanelContext context;

    public PendingChangesPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);
        render();
    }

    private void render() {
        getContent().removeAll();
        final ConfigStore store = context.store();
        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("CsPendingTitle")));

        final List<ConfigSection<?>> pending = store.sections().stream().filter(store::hasPending).toList();
        if (pending.isEmpty()) form.add(EmptyState.builder(context.translate("CsPendingNone")).compact(true).build());

        for (ConfigSection<?> section : pending) {
            final Revision revision = store.state(section).pending();
            form.add(rules.createRuleLabelLeft(context.name(section.id()) + (revision == null ? ""
                    : " — r" + revision.rev() + " — " + context.name(revision.actor()) + " — " + PanelContext.formatTime(revision.timestamp()))));
            form.add(PanelDialogs.compare(context.translate("CsActive"), store.activeXml(section),
                    context.translate("CsPending"), store.pendingXml(section)));

            // Côte à côte : retirer, et appliquer tout de suite quand l'application sait se redéployer.
            final List<Component> actions = new ArrayList<>();
            actions.add(PanelDialogs.action(context.translate("CsDiscard"), ButtonClass.buttonGrey, () ->
                    PanelDialogs.confirm(context, context.translate("CsDiscard"), context.translate("CsDiscardConfirm") + " " + context.name(section.id()), () -> {
                        store.discard(section, context.currentActor());
                        PanelDialogs.notify(context.translate("CsDiscarded"), true);
                        render();
                    })));
            context.redeployAction().ifPresent(redeploy -> actions.add(PanelDialogs.action(context.translate("CsApplyNow"),
                    ButtonClass.buttonRed, () -> PanelDialogs.confirm(context, context.translate("CsApplyNow"),
                            context.translate("CsApplyNowConfirm"), () -> applyNow(section, redeploy)))));
            form.createMultiColumnRow(actions.toArray(Component[]::new));
            form.add(rules.createRuleGuideLine());
        }

        if (!pending.isEmpty()) {
            if (context.restart().isSupervised()) {
                form.add(PanelDialogs.action(context.translate("CsRestartNow"), ButtonClass.buttonRed, context::confirmRestart));
            } else {
                form.add(Callout.builder(Tone.INFO, context.translate("CsRestartManual")).build());
            }
        }
        getContent().add(form);
    }

    private void applyNow(ConfigSection<?> section, Runnable redeploy) {
        final PromotionResult result = context.store().promote(section, context.currentActor());
        switch (result.outcome()) {
            case PROMOTED -> {
                redeploy.run();
                PanelDialogs.notify(context.translate("CsApplied") + " " + context.name(section.id()) + " r" + result.rev(), true);
            }
            case FAILED -> PanelDialogs.notify(context.translate("CsApplyFailed") + " " + result.error(), false);
            case NONE -> PanelDialogs.notify(context.translate("CsPendingNone"), true);
        }
        render();
    }
}
