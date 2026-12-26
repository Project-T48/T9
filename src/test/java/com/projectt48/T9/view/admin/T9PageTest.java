package com.projectt48.T9.view.admin;

import com.projectt48.T9.view.panel.PanelEntry;
import com.projectt48.T9.view.panel.PanelPage;
import com.vaadin.flow.router.Route;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le menu de la console et les adresses de ses pages, qui sont dans des favoris. */
class T9PageTest {

    private static final List<String> ADDRESSES = List.of("t9Dev", "t9Dev/domaines", "t9Dev/domaines/entrees-dns",
            "t9Dev/domaines/historique",
            "t9Dev/comptes", "t9Dev/comptes/preferences", "t9Dev/moteur", "t9Dev/reseau", "t9Dev/base-de-donnees",
            "t9Dev/base-de-donnees/sauvegardes",
            "t9Dev/configuration", "t9Dev/configuration/en-attente", "t9Dev/configuration/historique",
            "t9Dev/configuration/instantanes", "t9Dev/suivi", "t9Dev/suivi/alertes", "t9Dev/suivi/audit", "t9Dev/suivi/journaux");

    @Test
    void everyPageKeepsItsAddress() {
        assertEquals(ADDRESSES, Stream.of(T9Page.values()).map(T9Page::address).toList());
    }

    @Test
    void theMenuShowsEveryPageOnceUnderEightEntries() {
        final List<PanelEntry> entries = T9Page.entries();
        assertEquals(8, entries.size());
        assertEquals(ADDRESSES, entries.stream()
                .flatMap(entry -> entry.pages().stream().map(page -> PanelEntry.address(T9DevCenter.ROUTE, entry.path(), page.path())))
                .toList());
        for (PanelEntry entry : entries) {
            assertEquals("", entry.pages().getFirst().path(), entry.titleKey() + " : la première page a l'adresse de l'entrée");
        }
    }

    @Test
    void theRouteCoversAnEntryAndAPage() {
        assertEquals("t9Dev/:entry?/:page?", T9DevCenter.class.getAnnotation(Route.class).value());
        assertTrue(ADDRESSES.stream().allMatch(address -> address.split("/").length <= 3));
        assertEquals(T9Page.values().length, new TreeSet<>(ADDRESSES).size());
        assertEquals(T9Page.values().length, T9Page.entries().stream().map(PanelEntry::pages).mapToInt(List<PanelPage>::size).sum());
    }
}
