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
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.server.VaadinSession;

import java.util.List;
import java.util.Optional;

/**
 * Un centre d'exploitation : titre, bandeau d'état de la configuration, navigation vers le centre
 * jumeau et vers ceux de T10, puis un onglet par entrée du menu ; une entrée de plusieurs pages a ses
 * propres onglets.
 *
 * <p>Chaque page a son adresse : choisir un onglet y mène, et le navigateur peut la recharger, la garder
 * en favori ou y revenir. La vue doit déclarer une route qui couvre {@code centre/entrée/page}.
 *
 * <p>Calque de l'{@code AdminPanelBase} de T10, repris ici et non étendu : T10 ne connaît ni le socle
 * de configuration de l'application ni ses pages. Les centres de comptes de T10 restent atteignables,
 * par simple navigation.
 */
public abstract class AppPanelBase extends Composite<VerticalLayout> implements BeforeEnterObserver, HasDynamicTitle {

    private static final System.Logger LOG = System.getLogger(AppPanelBase.class.getName());

    /** La page montrée, et l'entrée qui la contient. */
    private record Shown(PanelEntry entry, PanelPage page) {
    }

    private final Div banner = new Div();
    private PanelContext context;
    private List<PanelEntry> menu;
    private TabLayout<PanelEntry> entryTabs;
    /** {@code null} quand l'entrée montrée n'a qu'une page. */
    private TabLayout<PanelPage> pageTabs;
    private Shown shown;
    /** Vrai pendant la pose des onglets : le premier s'ouvre de lui-même, sans que personne l'ait choisi. */
    private boolean filling;

    protected AppPanelBase() {
        getContent().setPadding(false);
        getContent().setMargin(false);
    }

    protected abstract String realmId();

    protected abstract Role panelRole();

    protected abstract String titleKey();

    protected abstract PanelContext createContext(VaadinSession session);

    /** L'adresse du centre, sans celle d'une page. */
    protected abstract String address();

    protected abstract List<PanelEntry> entries();

    /** Le centre jumeau — administration ↔ développement — s'il existe. */
    protected Optional<Class<? extends Component>> counterpartView() {
        return Optional.empty();
    }

    protected String counterpartLabelKey() {
        return "";
    }

    /** Appelé à l'arrivée, puis à chaque changement de page : le cadre, lui, n'est construit qu'une fois. */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (menu == null) menu = List.copyOf(entries());
        final Optional<Shown> requested = find(event.getLocation().getPath());
        if (requested.isEmpty()) {
            event.rerouteToError(NotFoundException.class);
            return;
        }
        shown = requested.get();
        if (entryTabs == null) {
            buildFrame(VaadinSession.getCurrent());
        } else {
            entryTabs.setActiveIndex(menu.indexOf(shown.entry()));
            if (pageTabs != null) pageTabs.setActiveIndex(shown.entry().pages().indexOf(shown.page()));
        }
        // sur un téléphone, le menu est une barre plus large que l'écran : une adresse peut ouvrir un onglet qu'on n'y voit pas
        entryTabs.getElement().executeJs("requestAnimationFrame(() => this.querySelectorAll('.tabsLabel.active')"
                + ".forEach(tab => tab.scrollIntoView({block: 'nearest', inline: 'nearest'})))");
        // la page précédente a pu déposer un changement
        banner.removeAll();
        banner.add(new ConfigBanner(context));
    }

    private Optional<Shown> find(String path) {
        final String requested = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        return menu.stream()
                .flatMap(entry -> entry.pages().stream().map(page -> new Shown(entry, page)))
                .filter(candidate -> address(candidate.entry(), candidate.page()).equals(requested))
                .findFirst();
    }

    private String address(PanelEntry entry, PanelPage page) {
        return PanelEntry.address(address(), entry.path(), page.path());
    }

    private void buildFrame(VaadinSession session) {
        this.context = createContext(session);
        T48Theme.apply(Prefs.isDarkTheme(VaadinSessionBridge.toHttpSession(session)));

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
        banner.setWidthFull();
        rules.createRuleCenter(banner);

        entryTabs = new TabLayout<>(TabLayout.Orientation.VERTICAL, false,
                entry -> Tab.lazy(context.translate(entry.titleKey()), entry.icon(), () -> open(entry)));
        entryTabs.setLabel(TabLayout.LABEL_COLLAPSE, context.translate("UiCollapseTabs"));
        fill(entryTabs, menu, shown.entry());
        rules.createRuleCenter(entryTabs);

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
        return context == null ? "" : context.translate(shown.page().titleKey()) + " — " + context.translate(titleKey());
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

    private <T> void fill(TabLayout<T> tabs, List<T> items, T opening) {
        // vaadinUi arrête un onglet à 1024 px et le fait défiler : avec la page, deux ou trois barres côte à côte
        tabs.getElement().getChildren()
                .filter(part -> part.getClassList().contains("tabsPanels"))
                .forEach(panels -> panels.getStyle().set("max-height", "none"));
        filling = true;
        tabs.add(items);
        tabs.setActiveIndex(items.indexOf(opening));
        filling = false;
    }

    /** Le contenu d'une entrée. {@code TabLayout} le demande à chaque ouverture : c'est le seul signe d'un onglet choisi. */
    private Component open(PanelEntry entry) {
        pageTabs = null;
        if (entry != shown.entry() && !choose(entry, entry.pages().getFirst())) return new Div();
        if (entry.pages().size() == 1) return build(entry.pages().getFirst());

        pageTabs = new TabLayout<>(TabLayout.Orientation.HORIZONTAL, false,
                page -> Tab.lazy(context.translate(page.titleKey()), page.icon(), () -> open(entry, page)));
        fill(pageTabs, entry.pages(), shown.page());
        return pageTabs;
    }

    private Component open(PanelEntry entry, PanelPage page) {
        if (page != shown.page() && !choose(entry, page)) return new Div();
        return build(page);
    }

    /**
     * Mène à l'adresse d'une page que l'utilisateur vient de choisir.
     *
     * @return faux s'il ne faut pas la construire : onglet ouvert pendant la pose, ou navigation refusée —
     * session finie, droit retiré —, et ce centre n'est alors plus à l'écran
     */
    private boolean choose(PanelEntry entry, PanelPage page) {
        if (filling) return false;
        UI.getCurrent().navigate(address(entry, page));
        return isAttached() && shown.page() == page;
    }

    /** Une page en panne s'affiche en panne, sans emporter le centre. */
    private Component build(PanelPage page) {
        try {
            final Component content = page.factory().apply(context);
            content.getElement().getStyle().set("max-height", "none");
            return content;
        } catch (RuntimeException failure) {
            LOG.log(System.Logger.Level.WARNING, "page " + page.titleKey() + " en échec", failure);
            return new Span(context.line("CsPageError", failure.getMessage()));
        }
    }
}
