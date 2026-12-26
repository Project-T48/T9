package com.projectt48.T9.view.admin;

import com.projectt48.T10.enums.Role;
import com.projectt48.T10.interfaces.AccountRealm;
import com.projectt48.T10.interfaces.RequiredPermission;
import com.projectt48.T10.security.T10Permissions;
import com.projectt48.T9.context.AccountBootstrap;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.view.ddns.T9PanelContext;
import com.projectt48.T9.view.panel.AppPanelBase;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelEntry;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteAlias;
import com.vaadin.flow.server.VaadinSession;

import java.util.List;

import static com.projectt48.T10.enums.RouteAccess.PRIVATE;

/**
 * La console de T9 : vue d'ensemble, domaines, comptes, moteur DDNS, réseau, base, configuration
 * révisionnée, suivi.
 *
 * <p>Les adresses des anciens écrans d'enregistrement et de réglages mènent aux pages qui les remplacent.
 */
@Route(T9DevCenter.ROUTE + "/:entry?/:page?")
@RouteAlias(T9DevCenter.OLD_REGISTER)
@RouteAlias(T9DevCenter.OLD_SETTING)
@AccountRealm(access = PRIVATE, valueRealm = T9.class)
@RequiredPermission(T10Permissions.INSTALLATION_STRUCTURE)
public class T9DevCenter extends AppPanelBase {

    public static final String ROUTE = "t9Dev";
    static final String OLD_REGISTER = "register";
    static final String OLD_SETTING = "setting";

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        switch (event.getLocation().getPath()) {
            case OLD_REGISTER -> event.forwardTo(T9Page.registrars.address());
            case OLD_SETTING -> event.forwardTo(T9Page.userSettings.address());
            default -> super.beforeEnter(event);
        }
    }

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
        return Role.DEV;
    }

    @Override
    protected String titleKey() {
        return "T9PanelTitle";
    }

    @Override
    protected PanelContext createContext(VaadinSession session) {
        return T9PanelContext.forOperators();
    }

    @Override
    protected List<PanelEntry> entries() {
        return T9Page.entries();
    }
}
