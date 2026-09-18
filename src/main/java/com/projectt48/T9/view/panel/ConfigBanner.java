/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T9.configstore.BootReport;
import com.projectt48.T9.configstore.ConfigStore;
import com.projectt48.T9.configstore.SectionState;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.ButtonClass;
import com.projectt48.vaadinUi.vaadinComposant.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;

import java.util.List;

/**
 * Le bandeau des centres : ce qui n'a pas été appliqué au démarrage, ce qui attend, ce qui a été
 * modifié hors de l'application, et si un redémarrage est possible.
 */
public final class ConfigBanner extends Composite<Div> {

    public ConfigBanner(PanelContext context) {
        final Rules rules = new Rules();
        final ConfigStore store = context.store();
        boolean alert = false;

        final BootReport report = store.lastBootReport();
        if (report != null) {
            for (String failed : report.failed()) {
                rules.add(rules.createRuleLabelGuidelineRed(context.translate("CsBannerBootFailed") + " " + failed));
                alert = true;
            }
            for (String error : report.errors()) {
                rules.add(rules.createRuleLabelGuidelineRed(context.translate("CsBannerBootFailed") + " " + error));
                alert = true;
            }
        }

        final List<SectionState> states = store.sections().stream().map(store::state).toList();
        for (SectionState state : states) {
            if (!state.readable() || !state.intact()) {
                rules.add(rules.createRuleLabelGuidelineRed(context.translate("CsBannerUnhealthy") + " " + state.id()));
                alert = true;
            }
        }

        final long pending = states.stream().filter(SectionState::hasPending).count();
        if (pending > 0) {
            rules.add(rules.createRuleLabelGuidelineGrey(context.translate("CsBannerPending") + " " + pending));
        }

        context.restart().requestedAt().ifPresent(at -> rules.add(rules.createRuleLabelGuidelineGrey(
                context.translate("CsBannerRestartRequested") + " " + PanelContext.formatTime(at.toEpochMilli()))));

        if (pending > 0 && context.restart().requestedAt().isEmpty()) {
            if (context.restart().isSupervised()) {
                rules.add(PanelDialogs.button(context.translate("CsRestartNow"), ButtonClass.buttonRed, context::confirmRestart));
            } else {
                rules.add(rules.createRuleLabelGuidelineGrey(context.translate("CsBannerNotSupervised")));
            }
        }

        if (!alert && pending == 0) {
            rules.add(rules.createRuleLabelGuidelineGrey(context.translate("CsBannerAllClear")));
        }
        getContent().add(rules);
    }
}
