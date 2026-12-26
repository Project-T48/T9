/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.vaadinUi.utils.FontAwesomeIcon;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Une entrée du menu d'un centre d'exploitation : les pages d'un même sujet, la première montrée d'abord.
 *
 * @param path  vide pour l'entrée qui a l'adresse du centre lui-même
 * @param icon  tout ce qui reste quand la colonne du menu est repliée
 */
public record PanelEntry(String path, String titleKey, FontAwesomeIcon icon, List<PanelPage> pages) {

    public PanelEntry {
        pages = List.copyOf(pages);
        if (pages.isEmpty()) throw new IllegalArgumentException("entrée sans page : " + titleKey);
    }

    /** {@code centre/entrée/page}, sans les parties vides. */
    public static String address(String... parts) {
        return Stream.of(parts).filter(part -> !part.isEmpty()).collect(Collectors.joining("/"));
    }
}
