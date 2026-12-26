package com.projectt48.T9.view.holder;

import com.projectt48.T10.enums.Role;
import com.projectt48.T10.interfaces.AccountRealm;
import com.projectt48.T9.context.AccountBootstrap;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.view.ddns.T9PanelContext;
import com.projectt48.T9.view.panel.AppPanelBase;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelEntry;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinSession;

import java.util.List;

import static com.projectt48.T10.enums.RouteAccess.PRIVATE;

/**
 * « Mes domaines » : l'espace où le titulaire d'un compte gère ses domaines, leurs entrées DNS et ses
 * préférences, sans droit particulier.
 *
 * <p>Il montre les composants de la console, pour le compte connecté seulement — voir {@link T9HolderPage}.
 */
@Route(T9HolderCenter.ROUTE + "/:page?")
@AccountRealm(access = PRIVATE, valueRealm = T9.class)
public class T9HolderCenter extends AppPanelBase {

    public static final String ROUTE = "mes-domaines";

    @Override
    protected String address() {
        return ROUTE;
    }

    @Override
    protected String realmId() {
        return AccountBootstrap.realmId();
    }

    @Override
    protected Role panelRole() {
        return Role.USER;
    }

    @Override
    protected String titleKey() {
        return "T9PanelHolderTitle";
    }

    @Override
    protected PanelContext createContext(VaadinSession session) {
        return T9PanelContext.forHolders();
    }

    @Override
    protected List<PanelEntry> entries() {
        return T9HolderPage.entries();
    }
}
