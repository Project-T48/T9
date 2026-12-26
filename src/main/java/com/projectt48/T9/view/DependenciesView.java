package com.projectt48.T9.view;

import com.projectt48.T10.enums.RouteAccess;
import com.projectt48.T10.interfaces.AccountRealm;
import com.projectt48.T10.vaadin.api.VaadinSessionBridge;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.functions.Dependencies;
import com.projectt48.T9.functions.T9Version;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.view.part.SiteFrame;
import com.projectt48.vaadinUi.components.cardcontainer.CardContainer;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.projectt48.vaadinUi.utils.T48Theme;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.VaadinSession;

import static com.projectt48.T10.functions.PreferenceByContext.isDarkTheme;

/**
 * « Versions et bibliothèques » : la version de T9 et de Java, puis une carte par bibliothèque, à déplier.
 * Même adresse, même accès et même contenu que la page de HiF. Le pied de toutes les pages y mène.
 */
@Route(DependenciesView.ROUTE)
@AccountRealm(access = RouteAccess.PUBLIC, valueRealm = T9.class)
public class DependenciesView extends Composite<VerticalLayout> implements BeforeEnterObserver, HasDynamicTitle {

    public static final String ROUTE = "dependencies";

    public DependenciesView() {
        getContent().setPadding(false);
        getContent().setMargin(false);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        T48Theme.apply(isDarkTheme(VaadinSessionBridge.toHttpSession(VaadinSession.getCurrent())));

        final Rules rules = new Rules();
        final CardContainer cards = new CardContainer();
        // le contour lumineux des cartes dépasse de 2 px : sans marge, la page défile de côté
        cards.getElement().getStyle().set("box-sizing", "border-box").set("padding-inline", "var(--space-3)");
        cards.createCard95(rules.createTitle(t("dependenciesTitle")),
                new Paragraph(t("dependenciesIntro").formatted(T9Version.version(), Runtime.version())));
        for (Dependencies.Loaded loaded : Dependencies.loaded()) cards.createCard45(card(loaded));

        getContent().removeAll();
        getContent().add(SiteFrame.page(cards));
    }

    @Override
    public String getPageTitle() {
        return t("dependenciesPageTitle");
    }

    /** Repliée : le nom et la version. Dépliée : à quoi elle sert, son adresse Maven, ses droits. */
    private static Details card(Dependencies.Loaded loaded) {
        final Dependencies.Dependency dependency = loaded.dependency();
        final Div summary = new Div(new Span(dependency.name()), loaded.version() == null
                ? new StatusBadge(t("dependenciesNotLoaded"), Tone.NEUTRAL)
                : new StatusBadge(loaded.version(), Tone.INFO));
        summary.getStyle().set("display", "flex").set("flex-wrap", "wrap").set("align-items", "center")
                .set("gap", "var(--space-3)");

        final Details details = new Details(summary, new Paragraph(t(dependency.textKey())), new SpecSheet()
                .add("Maven", dependency.coordinates())
                .add("Copyright", dependency.copyright())
                .add(t("dependenciesLicence"), dependency.licence() == null ? t("dependenciesNoLicence") : dependency.licence()));
        details.setWidthFull();
        return details;
    }

    private static String t(String key) {
        return I18n.translate(I18n.Bundle.general, key);
    }
}
