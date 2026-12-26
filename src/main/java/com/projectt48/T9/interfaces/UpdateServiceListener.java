package com.projectt48.T9.interfaces;

import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.Countdown;

/**
 * Ce que le moteur DDNS annonce, depuis ses propres fils et sans session : un écran passe par
 * {@code UI.access}, même pour traduire un texte. Un écouteur qui lève une exception est désabonné.
 * Chacun ne redéfinit que ce qu'il suit.
 */
public interface UpdateServiceListener {

    default void onStatusChanged(SyncState newStatus) {
    }

    /** Chaque seconde tant que le moteur tourne, sauf pendant un cycle. */
    default void onCountdownTick(Countdown snapshot) {
    }

    default void onCycleStarted() {
    }

    /** Deux fois par entrée mise à jour : avant l'appel au registrar, puis avec son résultat. */
    default void onItemProcessed(String idDomain, DnsEntry item) {
    }

    /** Un domaine vient d'être traité jusqu'au bout, par le cycle ou à la demande. */
    default void onDomainFinished(String idDomain) {
    }

    default void onCycleFinished() {
    }
}
