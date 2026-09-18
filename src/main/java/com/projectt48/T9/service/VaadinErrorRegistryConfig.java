package com.projectt48.T9.service;

import com.projectt48.T9.view.part.InfrastructureErrorPanel;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import com.vaadin.flow.server.startup.ApplicationRouteRegistry;

import java.util.Set;

public class VaadinErrorRegistryConfig implements VaadinServiceInitListener {

    @Override
    public void serviceInit(ServiceInitEvent event) {
        ApplicationRouteRegistry registry = ApplicationRouteRegistry.getInstance(
                event.getSource().getContext()
        );

        registry.setErrorNavigationTargets(Set.of(
                InfrastructureErrorPanel.Error400.class,
                InfrastructureErrorPanel.Error500.class

        ));
    }
}