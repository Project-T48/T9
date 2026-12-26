package com.projectt48.T9.view.part;

import com.projectt48.T10.api.Roles;
import com.projectt48.T10.enums.Role;
import com.projectt48.T10.vaadin.api.VaadinSessionBridge;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.enums.Length;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.functions.IdUtil;
import com.projectt48.T9.functions.T9Version;
import com.projectt48.logFacility.LogAPI;
import com.projectt48.vaadinUi.components.cardcontainer.CardContainer;
import com.projectt48.vaadinUi.components.errorpanel.ErrorPanel;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.maincontent.MainContent;
import com.projectt48.vaadinUi.components.playcircleanimation.PlayCircleAnimation;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.projectt48.vaadinUi.utils.T48Theme;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.ErrorParameter;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import jakarta.servlet.http.HttpServletResponse;

import static com.projectt48.T10.functions.PreferenceByContext.isDarkTheme;
import static com.projectt48.T9.enums.InternalString.release;
import static com.projectt48.T9.view.HomeView.NUMBER_VERSION;

/**
 * Les pages d'erreur 404 et 500.
 *
 * <p>La page 500, ouverte à tous, affichait la classe de l'exception, son message et la première ligne
 * de sa pile : des chemins, du SQL, une adresse de base. Le détail part désormais au journal sous une
 * référence ; la page montre la référence à tous, et le détail aux seuls développeurs. Les textes sont
 * traduits, et les conseils — se connecter sans téléphone, revenir dans trois jours — retirés.
 */
public class InfrastructureErrorPanel {

    private static final String CHANNEL = LogChannel.globalLog.getValue();
    private static final int DETAIL_FRAMES = 8;

    private static String describe(Throwable throwable) {
        if (throwable == null) return "—";
        final StringBuilder text = new StringBuilder(throwable.getClass().getName()).append(" : ").append(throwable.getMessage());
        final StackTraceElement[] stack = throwable.getStackTrace();
        for (int index = 0; index < Math.min(stack.length, DETAIL_FRAMES); index++) {
            text.append("\n    at ").append(stack[index]);
        }
        return text.toString();
    }

    private static boolean isDeveloper() {
        try {
            return Roles.hasRoleOnAnyAuthenticatedRealm(VaadinSessionBridge.toHttpSession(VaadinSession.getCurrent()), Role.DEV);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static boolean darkTheme() {
        try {
            return isDarkTheme(VaadinSessionBridge.toHttpSession(VaadinSession.getCurrent()));
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static String t(String key) {
        return I18n.translate(I18n.Bundle.general, key);
    }

    /**
     * Assemblage graphique mutualisé des pages d'erreur infrastructure.
     */
    private static void buildErrorContent(VerticalLayout mainLayout, String errorCode, String title, String description,
                                          String details, boolean darkTheme) {
        T48Theme.apply(darkTheme);

        final CardContainer cardContainer = new CardContainer();
        final Rules ruleCenter = new Rules();

        final Div cardError = cardContainer.createCard95();
        cardError.add(new ErrorPanel(errorCode, title, description));
        if (details != null) {
            cardError.add(ruleCenter.createRuleLabelLeft(t("errorDetails")), new Pre(details));
        }
        ruleCenter.createRuleCenter(cardError);
        ruleCenter.createRuleGuideLine();

        final Div cardDetails = cardContainer.createCard95();
        cardDetails.add(ruleCenter.createRuleLabelLeft(t("homeVersionName")));
        cardDetails.add(ruleCenter.createBoldSpan(T9Version.version()));
        cardDetails.add(ruleCenter.createRuleLabelLeft(t("homeVersionCode")));
        cardDetails.add(ruleCenter.createBoldSpan(NUMBER_VERSION));
        cardDetails.add(ruleCenter.createRuleLabelLeft(t("homeVersionBranch")));
        cardDetails.add(ruleCenter.createBoldSpan(release.getValue()));

        final Button homeButton = new Button(t("errorBackHome"), event -> UI.getCurrent().navigate(""));
        cardDetails.add(new ButtonRow(ButtonClass.buttonRed, homeButton));

        ruleCenter.createRuleCenter(cardDetails);
        cardContainer.add(ruleCenter);
        mainLayout.add(new MainContent(cardContainer));
    }

    @AnonymousAllowed
    public static class Error400 extends Composite<VerticalLayout> implements HasErrorParameter<NotFoundException>, HasDynamicTitle {

        @Override
        public String getPageTitle() {
            return "T9 — " + t("errorNotFoundTitle");
        }

        @Override
        public int setErrorParameter(BeforeEnterEvent event, ErrorParameter<NotFoundException> parameter) {
            final String description = t("errorNotFoundText") + " /" + event.getLocation().getPath();
            final boolean darkTheme = darkTheme();

            new PlayCircleAnimation(
                    this,
                    PlayCircleAnimation.getAnimationStyleByTheme(darkTheme),
                    () -> buildErrorContent(getContent(), "404", t("errorNotFoundTitle"), description, null, darkTheme)
            );

            return HttpServletResponse.SC_NOT_FOUND;
        }
    }

    @AnonymousAllowed
    public static class Error500 extends Composite<VerticalLayout> implements HasErrorParameter<Exception>, HasDynamicTitle {

        @Override
        public String getPageTitle() {
            return "T9 — " + t("errorInternalTitle");
        }

        @Override
        public int setErrorParameter(BeforeEnterEvent event, ErrorParameter<Exception> parameter) {
            final String reference = IdUtil.generate(Length.idShort);
            final Throwable throwable = parameter.getException();
            LogAPI.error(CHANNEL, "erreur " + reference + " sur /" + event.getLocation().getPath(), throwable);

            final String description = t("errorInternalText") + " " + t("errorReference") + " " + reference;
            final String details = isDeveloper() ? describe(throwable) : null;
            final boolean darkTheme = darkTheme();

            new PlayCircleAnimation(
                    this,
                    PlayCircleAnimation.getAnimationStyleByTheme(darkTheme),
                    () -> buildErrorContent(getContent(), "500", t("errorInternalTitle"), description, details, darkTheme)
            );

            return HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
        }
    }
}
