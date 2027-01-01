package com.projectt48.T9.view;

import com.projectt48.T10.enums.RouteAccess;
import com.projectt48.T10.interfaces.AccountRealm;
import com.projectt48.T10.vaadin.api.VaadinSessionBridge;
import com.projectt48.T9.context.AccountContext;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.view.admin.T9DevCenter;
import com.projectt48.T9.view.holder.T9HolderCenter;
import com.projectt48.T9.view.part.SiteFrame;
import com.projectt48.vaadinUi.components.cardcontainer.CardContainer;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.playcircleanimation.PlayCircleAnimation;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.projectt48.vaadinUi.utils.T48Theme;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteAlias;
import com.vaadin.flow.server.VaadinSession;
import jakarta.servlet.http.HttpSession;

import static com.projectt48.T10.functions.PreferenceByContext.isDarkTheme;

/**
 * L'accueil, ouvert à tous : ce que fait T9, qu'il tourne, et où aller ensuite. Il ne montre ni adresse IP
 * ni domaine.
 */
@Route("")
@RouteAlias("home")
@AccountRealm(access = RouteAccess.PUBLIC, valueRealm = T9.class)
public class HomeView extends Composite<VerticalLayout> implements BeforeEnterObserver, HasDynamicTitle {

    public HomeView() {
        getContent().setPadding(false);
        getContent().setMargin(false);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        getContent().removeAll();
        new PlayCircleAnimation(
                this,
                PlayCircleAnimation.getAnimationStyleByTheme(isDarkTheme(VaadinSessionBridge.toHttpSession(VaadinSession.getCurrent()))),
                this::content
        );
    }

    @Override
    public String getPageTitle() {
        return t("homePageTitle");
    }

    private void content() {
        T48Theme.apply(isDarkTheme(VaadinSessionBridge.toHttpSession(VaadinSession.getCurrent())));

        final Rules rules = new Rules();
        final CardContainer cards = new CardContainer();
        final Div card = cards.createCard95();
        card.getStyle().set("text-align", "center");
        // dans un bloc, pour être centré comme le texte
        final Div running = new Div(new StatusBadge(t("homeRunning"), Tone.SUCCESS));
        running.getStyle().set("margin-bottom", "var(--space-4)");
        card.add(rules.createTitle(t("homeTitle")),
                new Paragraph(t("homeText")),
                running,
                entrance());
        rules.createRuleCenter(card);
        cards.add(rules);

        getContent().add(SiteFrame.page(cards));
    }

    /** Le geste suivant du visiteur : se connecter, ouvrir la console, ou ses domaines s'il n'y a pas droit. */
    private static ButtonRow entrance() {
        final HttpSession session = AccountContext.getRawSession();
        if (AccountContext.getIdUser(session) == null) return go("homeSignIn", "login");
        return SiteFrame.canOpenConsole(session) ? go("homeOpenConsole", T9DevCenter.ROUTE) : go("homeMyDomains", T9HolderCenter.ROUTE);
    }

    private static ButtonRow go(String key, String route) {
        return new ButtonRow(ButtonClass.buttonBlue, new Button(t(key), event -> UI.getCurrent().navigate(route)));
    }

    private static String t(String key) {
        return I18n.translate(I18n.Bundle.general, key);
    }
}
