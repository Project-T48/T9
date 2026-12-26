/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T9.configstore.BootReport;
import com.projectt48.T9.configstore.ConfigStore;
import com.projectt48.T9.configstore.SectionState;
import com.projectt48.vaadinUi.components.feedback.Callout;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;

import java.util.List;

/**
 * Le bandeau des centres : ce qui n'a pas été appliqué au démarrage, ce qui attend, ce qui a été
 * modifié hors de l'application, et si un redémarrage est possible.
 * <p>
 * Un {@code Callout} par état, qui reste affiché tant que l'état dure : une erreur pour ce qui a
 * été refusé ou abîmé, un avertissement pour ce qui attend — le redémarrage, quand il peut être
 * demandé d'ici, est le geste de ce bandeau —, une information pour le reste.
 */
public final class ConfigBanner extends Composite<Div> {

    public ConfigBanner(PanelContext context) {
        final Div banners = getContent();
        final ConfigStore store = context.store();
        boolean alert = false;

        final BootReport report = store.lastBootReport();
        if (report != null) {
            for (String failed : report.failed()) {
                banners.add(callout(Tone.ERROR, context.translate("CsBannerBootFailed") + " " + failed));
                alert = true;
            }
            for (String error : report.errors()) {
                banners.add(callout(Tone.ERROR, context.translate("CsBannerBootFailed") + " " + error));
                alert = true;
            }
        }

        final List<SectionState> states = store.sections().stream().map(store::state).toList();
        for (SectionState state : states) {
            if (!state.readable() || !state.intact()) {
                banners.add(callout(Tone.ERROR, context.translate("CsBannerUnhealthy") + " " + context.name(state.id())));
                alert = true;
            }
        }

        final long pending = states.stream().filter(SectionState::hasPending).count();
        final boolean restartRequested = context.restart().requestedAt().isPresent();
        if (pending > 0) {
            final Callout.Builder waiting = Callout.builder(Tone.WARNING, context.translate("CsBannerPending") + " " + pending);
            if (!restartRequested && context.restart().isSupervised()) {
                waiting.action(PanelDialogs.button(context.translate("CsRestartNow"), context::confirmRestart));
            }
            banners.add(waiting.build());
        }

        context.restart().requestedAt().ifPresent(at -> banners.add(callout(Tone.INFO,
                context.translate("CsBannerRestartRequested") + " " + PanelContext.formatTime(at.toEpochMilli()))));

        if (pending > 0 && !restartRequested && !context.restart().isSupervised()) {
            banners.add(callout(Tone.INFO, context.translate("CsBannerNotSupervised")));
        }

        if (!alert && pending == 0) {
            banners.add(callout(Tone.SUCCESS, context.translate("CsBannerAllClear")));
        }
    }

    private static Callout callout(Tone tone, String message) {
        return Callout.builder(tone, message).build();
    }
}
