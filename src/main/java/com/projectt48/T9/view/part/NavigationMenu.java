package com.projectt48.T9.view.part;

import com.projectt48.T10.vaadin.api.VaadinMenu;
import com.projectt48.vaadinUi.records.NavMenuItem;
import com.projectt48.vaadinUi.components.navigation.Navigation;

import java.util.List;

/**
 * Menu de navigation de T9, source unique des entrées affichées par {@link Navigation}.
 * <p>
 * <b>Pourquoi cette classe existe.</b> Depuis vaadinUi 2.0.1, {@code Navigation} attend une
 * {@code List<NavMenuItem>} explicite : c'est à l'application de décrire son menu.
 *
 * <h2>Un piège du composant</h2>
 * {@code Navigation.buildMenuTree} <b>ignore silencieusement</b> toute entrée dont l'{@code url}
 * est nulle ou vide. L'accueil est déclaré {@code @Route("")}, si bien qu'utiliser cette chaîne
 * vide ferait disparaître l'entrée sans le moindre message : c'est l'alias {@code @RouteAlias("home")}
 * qui est employé ici, et qui mène au même écran.
 *
 * @see NavMenuItem.NavCategory
 */
public final class NavigationMenu {

    /**
     * L'accueil public, et la console : enregistrement, réglages et exploitation y sont réunis.
     */
    private static final List<NavMenuItem> ITEMS = List.of(
            new NavMenuItem("home", "Accueil", NavMenuItem.NavCategory.SIMPLE_LINK, "Accueil"),
            // réservé au rôle DEV : T10 renvoie les autres comptes vers la connexion
            new NavMenuItem("t9Dev", "Console", NavMenuItem.NavCategory.SIMPLE_LINK, "Console"));

    private NavigationMenu() {
        // Classe utilitaire
    }

    /**
     * Un composant de navigation neuf, prêt à être ajouté à un conteneur.
     * <p>
     * Une instance par appel, et non une instance partagée : un composant Vaadin n'appartient qu'à
     * un seul parent, et le réutiliser d'une vue à l'autre le retirerait de la précédente.
     */
    public static Navigation create() {

        Navigation navigation = new Navigation(ITEMS);
        navigation.setEndComponent(VaadinMenu.create());
        return navigation;
    }

    /**
     * Les entrées seules, pour un appelant qui construit lui-même son {@link Navigation}.
     */
    public static List<NavMenuItem> items() {
        return ITEMS;
    }
}
