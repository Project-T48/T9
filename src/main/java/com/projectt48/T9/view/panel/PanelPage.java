/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.vaadin.flow.component.Component;

import java.util.function.Function;

/**
 * Une page d'un centre d'exploitation : son adresse sous celle de son entrée, son titre, son icône, et
 * de quoi construire son contenu — à chaque ouverture, pour qu'il montre l'état du moment.
 *
 * @param path vide pour la première page d'une entrée : elle a l'adresse de l'entrée
 */
public record PanelPage(String path, String titleKey, FontAwesomeIcon icon, Function<PanelContext, Component> factory) {
}
