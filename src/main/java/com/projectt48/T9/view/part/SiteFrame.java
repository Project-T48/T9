package com.projectt48.T9.view.part;

import com.projectt48.T10.api.Permissions;
import com.projectt48.T10.api.Prefs;
import com.projectt48.T10.security.T10Permissions;
import com.projectt48.T10.vaadin.api.VaadinMenu;
import com.projectt48.T9.context.AccountBootstrap;
import com.projectt48.T9.context.AccountContext;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.functions.T9Version;
import com.projectt48.T9.view.DependenciesView;
import com.projectt48.T9.view.admin.T9DevCenter;
import com.projectt48.T9.view.holder.T9HolderCenter;
import com.projectt48.logFacility.LogAPI;
import com.projectt48.vaadinUi.components.feedback.Skeleton;
import com.projectt48.vaadinUi.components.maincontent.MainContent;
import com.projectt48.vaadinUi.components.site.SiteFooter;
import com.projectt48.vaadinUi.components.site.SiteHeader;
import com.projectt48.vaadinUi.records.NavMenuItem;
import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.projectt48.vaadinUi.utils.FontAwesomeStyle;
import com.projectt48.vaadinUi.utils.T48Theme;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HtmlComponent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import jakarta.servlet.http.HttpSession;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * L'en-tête et le pied de toutes les pages : celles de T9, et celles de T10 pour ce realm — connexion,
 * inscription, compte, centres —, qui les demandent à la classe du realm.
 *
 * <p>Un composant neuf à chaque appel : un composant Vaadin n'a qu'un parent.
 */
public final class SiteFrame {

    /** La place que le pied de vaadinUi laisse, sur un petit écran, à un menu flottant que T9 n'a plus. */
    private static final String FLOATING_MENU_RESERVE = "--site-footer-reserve";

    private SiteFrame() {
    }

    /** Une page de T9 avec son cadre. Une page d'erreur doit s'afficher même si T10 ne répond pas. */
    public static MainContent page(Component... children) {
        return MainContent.withHeaderFooterAndSkeleton(orNothing(SiteFrame::header), orNothing(SiteFrame::footer),
                orNothing(() -> Skeleton.page().setLabel(Skeleton.LABEL_LOADING, t("UiLoading"))), children);
    }

    public static SiteHeader header() {
        final HttpSession session = AccountContext.getRawSession();
        final String idUser = AccountContext.getIdUser(session);

        final Div end = new Div();
        end.getStyle().set("display", "flex").set("align-items", "center").set("gap", "var(--space-3)");
        if (idUser != null) end.add(themeButton(idUser));
        end.add(VaadinMenu.create());

        final SiteHeader header = new SiteHeader("T9", items(session, idUser))
                .setLogo(logo())
                .setEndComponent(end)
                .setLabel(SiteHeader.LABEL_NAVIGATION, t("UiNavigation"))
                .setLabel(SiteHeader.LABEL_TOGGLE, t("UiToggleMenu"));
        header.addAttachListener(event -> connectionTexts(event.getUI()));
        return header;
    }

    /** Sans texte de remplacement : le nom, à côté, le dit déjà. */
    private static Image logo() {
        final Image logo = new Image("icons/t9-40.png", "");
        logo.getElement().setAttribute("srcset", "icons/t9-80.png 2x");
        return logo;
    }

    public static SiteFooter footer() {
        final SiteFooter footer = new SiteFooter(List.of(link(DependenciesView.ROUTE, "menuDependencies")))
                .setEndComponent(new Span("T9 " + T9Version.version()))
                .setLabel(SiteFooter.LABEL_NAVIGATION, t("UiFooter"));
        footer.getElement().getStyle().set(FLOATING_MENU_RESERVE, "var(--space-4)");
        return footer;
    }

    /** Peut ouvrir la console : le droit que sa route demande. */
    public static boolean canOpenConsole(HttpSession session) {
        return Permissions.has(AccountBootstrap.realmId(), session, T10Permissions.INSTALLATION_STRUCTURE);
    }

    /**
     * « Mes domaines » est ouvert à tout compte. La console n'est pas proposée à un compte à qui elle serait
     * refusée. Sans compte connecté, les deux le sont : T10 fait passer par la connexion, puis y ramène.
     *
     * <p>L'accueil est désigné par son alias : vaadinUi ignore une entrée dont l'adresse est vide.
     */
    private static List<NavMenuItem> items(HttpSession session, String idUser) {
        final List<NavMenuItem> items = new ArrayList<>();
        items.add(link("home", "menuHome"));
        items.add(link(T9HolderCenter.ROUTE, "menuMyDomains"));
        if (idUser == null || canOpenConsole(session)) items.add(link(T9DevCenter.ROUTE, "menuConsole"));
        return items;
    }

    private static NavMenuItem link(String route, String key) {
        return new NavMenuItem(route, t(key), NavMenuItem.NavCategory.SIMPLE_LINK, t(key));
    }

    /** Clair ou sombre, gardé dans les préférences du compte : sans compte, rien ne le retiendrait. */
    private static Button themeButton(String idUser) {
        final Button button = new Button();
        showTheme(button, Prefs.isDarkTheme(AccountContext.getRawSession()));
        button.addClickListener(event -> {
            final HttpSession session = AccountContext.getRawSession();
            final boolean dark = !Prefs.isDarkTheme(session);
            Prefs.updatePreferences(idUser, dark, Prefs.getLocale(session));
            T48Theme.apply(dark);
            showTheme(button, dark);
        });
        return button;
    }

    private static void showTheme(Button button, boolean dark) {
        final HtmlComponent glyph = new HtmlComponent("i");
        FontAwesomeIcon.of(FontAwesomeStyle.SOLID, dark ? "sun" : "moon").applyTo(glyph);
        final String text = t(dark ? "themeToLight" : "themeToDark");
        button.setIcon(glyph);
        button.setAriaLabel(text);
        button.setTooltipText(text);
    }

    /** Ce que Vaadin affiche quand le serveur ne répond plus — à chaque redémarrage de T9 —, en anglais sinon. */
    private static void connectionTexts(UI ui) {
        ui.getReconnectDialogConfiguration().setDialogText(t("UiReconnecting"));
        ui.getPage().executeJs("""
                const indicator = window.Vaadin && window.Vaadin.connectionIndicator;
                if (indicator) {
                    indicator.onlineText = $0;
                    indicator.offlineText = $1;
                    indicator.reconnectingText = $2;
                }
                """, t("UiOnline"), t("UiOffline"), t("UiReconnecting"));
    }

    private static <C extends Component> C orNothing(Supplier<C> part) {
        try {
            return part.get();
        } catch (RuntimeException unavailable) {
            LogAPI.warn(LogChannel.globalLog.getValue(), "page affichée sans son cadre : " + unavailable);
            return null;
        }
    }

    private static String t(String key) {
        return I18n.translate(I18n.Bundle.general, key);
    }
}
