package com.projectt48.T9.realm;

import com.projectt48.T10.interfaces.FullRealmDefinition;
import com.projectt48.T9.view.part.NavigationMenu;
import com.vaadin.flow.component.Component;

import java.util.HashSet;
import java.util.Set;

public class T9 implements FullRealmDefinition {

    @Override
    public Set<Class<?>> unguardedServlets() {
        Set<Class<?>> set = new HashSet<>();
        set.add(org.apache.jasper.servlet.JspServlet.class);
        set.add(org.apache.catalina.servlets.DefaultServlet.class);
        return set;
    }

    @Override
    public Component createHeader() {
        return NavigationMenu.create();
    }
}
