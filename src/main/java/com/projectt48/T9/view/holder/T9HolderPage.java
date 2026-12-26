package com.projectt48.T9.view.holder;

import com.projectt48.T9.context.AccountContext;
import com.projectt48.T9.records.EntryChange;
import com.projectt48.T9.service.HistoryService;
import com.projectt48.T9.view.ddns.T9DomainEntries;
import com.projectt48.T9.view.ddns.T9DomainList;
import com.projectt48.T9.view.ddns.T9EntryChanges;
import com.projectt48.T9.view.ddns.T9SettingsForm;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelEntry;
import com.projectt48.T9.view.panel.PanelPage;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.projectt48.vaadinUi.utils.FontAwesomeStyle;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Les pages de l'espace du titulaire. Une adresse publiée ne change plus : elle est dans des favoris.
 *
 * <p>Une page reçoit l'identifiant du compte connecté, lu dans la session au moment où elle se construit. Il ne
 * vient jamais de l'adresse ni de l'écran : c'est ce qui sépare les comptes entre eux.
 */
enum T9HolderPage {
    domains("", "T9PanelDomains", "globe", T9HolderPage::domains),
    entries("entrees-dns", "T9PanelDns", "sitemap", titled("T9PanelDns", T9DomainEntries::new)),
    history("historique", "T9PanelHistory", "timeline", T9HolderPage::history),
    settings("preferences", "T9PanelUserSettings", "sliders", titled("T9PanelUserSettings", T9SettingsForm::new));

    private final String path;
    private final String titleKey;
    private final String icon;
    private final BiFunction<PanelContext, String, Component> factory;

    T9HolderPage(String path, String titleKey, String icon, BiFunction<PanelContext, String, Component> factory) {
        this.path = path;
        this.titleKey = titleKey;
        this.icon = icon;
        this.factory = factory;
    }

    static List<PanelEntry> entries() {
        return Arrays.stream(values()).map(page -> {
            final FontAwesomeIcon icon = FontAwesomeIcon.of(FontAwesomeStyle.SOLID, page.icon);
            return new PanelEntry(page.path, page.titleKey, icon, List.of(new PanelPage("", page.titleKey, icon,
                    context -> page.factory.apply(context, connected()))));
        }).toList();
    }

    String address() {
        return PanelEntry.address(T9HolderCenter.ROUTE, path);
    }

    private static String connected() {
        final String idUser = AccountContext.getIdUser(AccountContext.getRawSession());
        if (idUser == null) throw new IllegalStateException("aucun compte connecté");
        return idUser;
    }

    private static Component domains(PanelContext context, String idUser) {
        final HolderOverview overview = new HolderOverview(context, idUser);
        final T9DomainList list = new T9DomainList(context, idUser);
        list.onChange(overview::refresh);
        return stack(overview, title(context, "T9PanelDomains"), list);
    }

    private static Component history(PanelContext context, String idUser) {
        final GridTable<EntryChange> changes = T9EntryChanges.table(context, false);
        context.attempt(() -> changes.setItems(HistoryService.changes(idUser, T9EntryChanges.SHOWN)));
        return stack(title(context, "T9PanelHistoryEntries"), new FormComponent().add(changes));
    }

    private static BiFunction<PanelContext, String, Component> titled(String titleKey, BiFunction<PanelContext, String, Component> content) {
        return (context, idUser) -> stack(title(context, titleKey), content.apply(context, idUser));
    }

    /** Centré, comme les titres que les pages de la console posent dans un formulaire. */
    private static Component title(PanelContext context, String key) {
        final Div title = new Div(new Rules().createTitle(context.translate(key)));
        title.getStyle().set("text-align", "center").set("margin", "var(--space-4) 0");
        return title;
    }

    private static Div stack(Component... parts) {
        final Div stack = new Div(parts);
        stack.setWidthFull();
        return stack;
    }
}
