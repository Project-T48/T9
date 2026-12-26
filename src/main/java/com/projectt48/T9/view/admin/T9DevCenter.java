package com.projectt48.T9.view.admin;

import com.projectt48.T10.enums.Role;
import com.projectt48.T10.interfaces.AccountRealm;
import com.projectt48.T10.interfaces.RequiredPermission;
import com.projectt48.T10.security.T10Permissions;
import com.projectt48.T9.context.AccountBootstrap;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.view.panel.AppPanelBase;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelPage;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteAlias;
import com.vaadin.flow.server.VaadinSession;

import java.util.List;

import static com.projectt48.T10.enums.RouteAccess.PRIVATE;

/**
 * La console de T9 : état du service, gestion DDNS (moteur, utilisateurs, préférences, registrars,
 * entrées DNS), réseau, base, configuration révisionnée, processus.
 *
 * <p>Les adresses des anciens écrans d'enregistrement et de réglages mènent aux pages qui les remplacent.
 */
@Route("t9Dev")
@RouteAlias("register")
@RouteAlias("setting")
@AccountRealm(access = PRIVATE, valueRealm = T9.class)
@RequiredPermission(T10Permissions.INSTALLATION_STRUCTURE)
public class T9DevCenter extends AppPanelBase {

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
        return T9Page.context();
    }

    @Override
    protected List<PanelPage> pages() {
        return T9Page.all();
    }

    @Override
    protected int openingTab(String path) {
        return switch (path) {
            case "register" -> T9Page.registrars.ordinal();
            case "setting" -> T9Page.userSettings.ordinal();
            default -> T9Page.dashboard.ordinal();
        };
    }
}
