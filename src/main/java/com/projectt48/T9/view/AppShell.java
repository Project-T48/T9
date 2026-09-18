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
    }
}