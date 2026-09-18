package com.projectt48.T9.view;

import com.projectt48.T10.enums.Role;
import com.projectt48.T10.enums.RouteAccess;
import com.projectt48.T10.functions.VaadinSessionBridge;
import com.projectt48.T10.interfaces.AccountRealm;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.view.part.NavigationMenu;
import com.projectt48.vaadinUi.utils.T48Theme;
import com.projectt48.vaadinUi.vaadinComposant.cardcontainer.CardContainer;
import com.projectt48.vaadinUi.vaadinComposant.cube.Cube;
import com.projectt48.vaadinUi.vaadinComposant.maincontent.MainContent;
import com.projectt48.vaadinUi.vaadinComposant.playcircleanimation.PlayCircleAnimation;
import com.projectt48.vaadinUi.vaadinComposant.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteAlias;
import com.vaadin.flow.server.VaadinSession;

import static com.projectt48.T10.functions.PreferenceByContext.isDarkTheme;
import static com.projectt48.T9.enums.InternalString.release;

@Route("")
@RouteAlias("home")
@AccountRealm(access = RouteAccess.PUBLIC, valueRealm = T9.class, requiredRoleForNoPublicAccess = Role.ADMIN)
public class HomeView extends Composite<VerticalLayout> implements BeforeEnterObserver {

    public static final String NUMBER_VERSION = "1";
    public static final String CODE_VERSION = "1.0.0";

    /** Méthode jamais appelée jusqu'ici ({@code viewHome}) : c'était le constructeur. */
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

    /**
     * Méthode d'assemblage graphique de l'interface
     */
    private void content() {
        T48Theme.apply(isDarkTheme(VaadinSessionBridge.toHttpSession(VaadinSession.getCurrent())));

        CardContainer cardContainer = new CardContainer();
        cardContainer.add(NavigationMenu.create());

        Rules ruleCenter = new Rules();
        Div card95 = cardContainer.createCard95();

        Cube animationCube = new Cube();

        card95.add(
                ruleCenter.createTitle(I18n.translate(I18n.Bundle.general, "homeTitle")), animationCube);
        ruleCenter.createRuleGuideLine();

        card95.add(ruleCenter.createWelcomeSection(
                I18n.translate(I18n.Bundle.general, "homeWelcomePart0"),
                I18n.translate(I18n.Bundle.general, "homeWelcomePart1"),
                I18n.translate(I18n.Bundle.general, "homeWelcomePart2"))
        );

        ruleCenter.createRuleCenter(card95);
        ruleCenter.createRuleGuideLine();
        card95 = cardContainer.createCard95();

        card95.add(ruleCenter.createRuleLabelLeft(I18n.translate(I18n.Bundle.general, "homeVersionName")));
        card95.add(ruleCenter.createBoldSpan(CODE_VERSION));

        card95.add(ruleCenter.createRuleLabelLeft(I18n.translate(I18n.Bundle.general, "homeVersionCode")));
        card95.add(ruleCenter.createBoldSpan(NUMBER_VERSION));

        card95.add(ruleCenter.createRuleLabelLeft(I18n.translate(I18n.Bundle.general, "homeVersionBranch")));
        card95.add(ruleCenter.createBoldSpan(release.getValue()));

        ruleCenter.createRuleCenter(ruleCenter.createRuleCenter(card95));
        cardContainer.add(ruleCenter);

        getContent().add(new MainContent(cardContainer));
    }
}
