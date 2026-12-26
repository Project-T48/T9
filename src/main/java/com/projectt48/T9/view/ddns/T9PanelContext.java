package com.projectt48.T9.view.ddns;

import com.projectt48.T9.context.I18n;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.panel.PanelContext;
import com.vaadin.flow.router.QueryParameters;

import java.util.Arrays;
import java.util.List;

/** Ce que T9 donne aux écrans de ses deux centres : la console et l'espace des titulaires. */
public final class T9PanelContext {

    /** Le compte et le domaine choisis, dans l'adresse d'une page. Elle est dans des favoris : ces noms ne changent plus. */
    public static final String ACCOUNT = "compte";
    public static final String DOMAIN = "domaine";

    private T9PanelContext() {
    }

    /** T9 ne se redéploie pas à chaud : ses changements passent par un redémarrage. */
    public static PanelContext forOperators() {
        return new PanelContext(T9ConfigStore.store(), T9ConfigStore.snapshots(), T9ConfigStore.restart(),
                T9PanelContext::translate, T9ConfigStore::currentActor, T9Names::of, null,
                Arrays.stream(LogChannel.values()).map(LogChannel::getValue).toList(), true, QueryParameters.empty());
    }

    /** Ni instantanés, ni redémarrage, ni journaux. Le socle ne sert qu'à inscrire les gestes dans l'audit. */
    public static PanelContext forHolders() {
        return new PanelContext(T9ConfigStore.store(), null, null, T9PanelContext::translate, T9ConfigStore::currentActor,
                T9Names::of, null, List.of(), false, QueryParameters.empty());
    }

    private static String translate(String key) {
        return I18n.translate(I18n.Bundle.general, key);
    }
}
