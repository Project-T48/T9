package com.projectt48.T9.records;

import java.util.List;

/**
 * Ce qu'un rechargement de zone a changé dans T9, par noms d'entrées. Rien ne change chez le registrar.
 *
 * @param added      nouvelles dans la zone : ajoutées sans être suivies
 * @param removed    absentes de la zone : retirées
 * @param narrowed   suivies en IPv4 et IPv6, et désormais sur la seule adresse qui reste
 * @param unfollowed gardées, mais leur suivi s'arrête : l'adresse qu'elles suivaient n'existe plus
 */
public record ZoneChanges(List<String> added, List<String> removed, List<String> narrowed, List<String> unfollowed) {

    public ZoneChanges {
        added = List.copyOf(added);
        removed = List.copyOf(removed);
        narrowed = List.copyOf(narrowed);
        unfollowed = List.copyOf(unfollowed);
    }

    public boolean isEmpty() {
        return added.isEmpty() && removed.isEmpty() && narrowed.isEmpty() && unfollowed.isEmpty();
    }
}
