package com.projectt48.T9.view;

import com.projectt48.vaadinUi.interfaces.HasBaseStyle;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.server.AppShellSettings;
import com.vaadin.flow.shared.communication.PushMode;

@Push(PushMode.AUTOMATIC)
public class AppShell implements AppShellConfigurator, HasBaseStyle {

    public void configurePage(AppShellSettings settings) {
        // 1. Configuration du Viewport de base
        settings.setViewport("width=device-width, initial-scale=1");
        // 2. L'icône de l'onglet : le globe et « T9 », sans la flèche ni « DDNS », illisibles à cette taille
        for (int size : new int[]{16, 32, 48}) {
            settings.addFavIcon("icon", "icons/t9-onglet-" + size + ".png", size + "x" + size);
        }
        // celle d'un téléphone qui garde T9 sur son écran d'accueil
        settings.addFavIcon("apple-touch-icon", "icons/t9-192.png", "192x192");
    }
}