package com.projectt48.T9.realm;

import com.projectt48.T10.interfaces.FullRealmDefinition;
import com.projectt48.T10.records.RegistrationStep;
import com.projectt48.T10.vaadin.interfaces.ViewHeaderFooterSupport;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.view.part.SiteFrame;
import com.projectt48.T9.view.registration.T9SettingsStep;
import com.vaadin.flow.component.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class T9 implements FullRealmDefinition, ViewHeaderFooterSupport {

    /**
     * L'instance T10 de T9 (dossier de données, préfixe des bases sur un serveur) : la donner fait de
     * ce realm le realm par défaut. Elle ne change jamais, une autre valeur serait une autre instance.
     */
    @Override
    public String instance() {
        return "t9";
    }

    /** Nom affiché par les écrans T10 (connexion, panel d'administration). */
    @Override
    public String appName() {
        return "T9";
    }

    @Override
    public Set<Class<?>> unguardedServlets() {
        Set<Class<?>> set = new HashSet<>();
        set.add(org.apache.jasper.servlet.JspServlet.class);
        set.add(org.apache.catalina.servlets.DefaultServlet.class);
        return set;
    }

    /** Le cadre des pages de T10 pour ce realm est celui de T9 — voir {@link SiteFrame}. */
    @Override
    public Component createHeader() {
        return SiteFrame.header();
    }

    @Override
    public Component createFooter() {
        return SiteFrame.footer();
    }

    /**
     * Les réglages DDNS de chaque compte — voir {@link T9SettingsStep}, qui laisse passer sans rien
     * demander un compte qui a déjà les siens.
     */
    @Override
    public List<RegistrationStep> registrationSteps() {
        return List.of(RegistrationStep.required(T9SettingsStep.class)
                .titled(I18n.Bundle.general.getNameFile(), "T9SettingsStepTitle"));
    }
}
