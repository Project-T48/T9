/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.vaadin.flow.component.Component;

import java.util.function.Function;

/**
 * Un onglet d'un centre d'exploitation : sa clé de titre, son icône — tout ce qui
 * reste quand la colonne des onglets est repliée —, et de quoi construire son contenu — à
 * chaque ouverture de l'onglet, pour qu'il montre l'état du moment.
 */
public record PanelPage(String titleKey, FontAwesomeIcon icon, Function<PanelContext, Component> factory) {
}
