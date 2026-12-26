/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T10.api.Prefs;
import com.projectt48.T10.api.Realms;
import com.projectt48.T10.api.Roles;
import com.projectt48.T10.enums.Role;
import com.projectt48.T10.records.AppConfig;
import com.projectt48.T10.vaadin.api.VaadinSessionBridge;
import com.projectt48.T10.vaadin.functions.ViewHeaderFooter;
import com.projectt48.vaadinUi.components.feedback.Skeleton;
import com.projectt48.vaadinUi.components.maincontent.MainContent;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.projectt48.vaadinUi.components.tablayout.Tab;
import com.projectt48.vaadinUi.components.tablayout.TabLayout;
import com.projectt48.vaadinUi.utils.T48Theme;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.server.VaadinSession;

import java.util.List;
import java.util.Optional;

/**
 * Un centre d'exploitation : titre, bandeau d'état de la configuration, navigation vers le centre
 * jumeau et vers ceux de T10, puis un onglet par page.
 *
 * <p>Calque de l'{@code AdminPanelBase} de T10, repris ici et non étendu : T10 ne connaît ni le socle
 * de configuration de l'application ni ses pages. Les centres de comptes de T10 restent atteignables,
 * par simple navigation.
 */
public abstract class AppPanelBase extends Composite<VerticalLayout> implements BeforeEnterObserver, HasDynamicTitle {

    private static final System.Logger LOG = System.getLogger(AppPanelBase.class.getName());

    private PanelContext context;

    protected AppPanelBase() {
        getContent().setPadding(false);
        getContent().setMargin(false);
    }

    protected abstract String realmId();

    protected abstract Role panelRole();

    protected abstract String titleKey();

    protected abstract PanelContext createContext(VaadinSession session);

    protected abstract List<PanelPage> pages();

    /** Le centre jumeau — administration ↔ développement — s'il existe. */
    protected Optional<Class<? extends Component>> counterpartView() {
        return Optional.empty();
    }

    protected String counterpartLabelKey() {
        return "";
    }

    /** L'onglet montré à l'arrivée, d'après l'adresse demandée ; le premier par défaut. */
    protected int openingTab(String path) {
        return 0;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        final VaadinSession session = VaadinSession.getCurrent();
        this.context = createContext(session);
        T48Theme.apply(Prefs.isDarkTheme(VaadinSessionBridge.toHttpSession(session)));
        getContent().removeAll();

        final Rules rules = new Rules();
        final H1 title = rules.createTitle(context.translate(titleKey()));
        title.getStyle().setMargin("0");
        // titre et liens sur une ligne : la place va aux données
        final HorizontalLayout top = new HorizontalLayout(title, navigation(session));
        top.setWidthFull();
        top.setWrap(true);
        top.setAlignItems(FlexComponent.Alignment.CENTER);
        top.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        rules.createRuleCenter(top);
        rules.createRuleCenter(new ConfigBanner(context));

        final TabLayout<PanelPage> tabs = new TabLayout<>(TabLayout.Orientation.VERTICAL, false,
                page -> Tab.lazy(context.translate(page.titleKey()), page.icon(), () -> build(page)));
        tabs.setLabel(TabLayout.LABEL_COLLAPSE, context.translate("UiCollapseTabs"));
        tabs.add(pages());
        final int opening = openingTab(event.getLocation().getPath());
        if (opening != tabs.getActiveIndex()) tabs.setActiveIndex(opening);
        rules.createRuleCenter(tabs);

        final Optional<AppConfig> config = Realms.getRealmConfig(realmId());
        getContent().add((config.isPresent()
                ? ViewHeaderFooter.mainContent(config.get(), rules)
                : new MainContent(rules))
                .setLoadingSkeleton(Skeleton.page().setLabel(Skeleton.LABEL_LOADING, context.translate("UiLoading"))));
    }

    /**
     * Un centre est un écran de travail : surfaces opaques, espacements serrés. Posé sur le corps de la
     * page — les fenêtres s'ouvrent hors de la vue — et de cet onglet du navigateur seulement : la densité
     * de session suivrait l'utilisateur sur les autres pages.
     */
    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        T48Theme.density((HasElement) event.getUI(), T48Theme.Density.COMPACT);
    }

    @Override
    protected void onDetach(DetachEvent event) {
        T48Theme.density((HasElement) event.getUI(), null);
        super.onDetach(event);
    }

    @Override
    public String getPageTitle() {
        return context == null ? "" : context.translate(titleKey());
    }

    private HorizontalLayout navigation(VaadinSession session) {
        final HorizontalLayout row = new HorizontalLayout();
        counterpartView().ifPresent(target -> {
            final Role other = panelRole() == Role.DEV ? Role.ADMIN : Role.DEV;
            if (Roles.hasRoleOnAnyAuthenticatedRealm(VaadinSessionBridge.toHttpSession(session), other)) {
                row.add(PanelDialogs.button(context.translate(counterpartLabelKey()),
                        () -> UI.getCurrent().navigate(target)));
            }
        });
        final String accountsCenter = panelRole() == Role.DEV ? "devCenter" : "adminCenter";
        row.add(PanelDialogs.button(context.translate("CsOpenAccountsCenter"),
                () -> UI.getCurrent().navigate(accountsCenter)));
        return row;
    }

    /** Une page en panne s'affiche en panne, sans emporter le centre. */
    private Component build(PanelPage page) {
        try {
            return page.factory().apply(context);
        } catch (RuntimeException failure) {
            LOG.log(System.Logger.Level.WARNING, "page " + page.titleKey() + " en échec", failure);
            return new Span(context.line("CsPageError", failure.getMessage()));
        }
    }
}
