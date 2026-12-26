package com.projectt48.T9.enums;

public enum SyncState {
    STOPPED,    // Le moteur est à l'arrêt complet
    IDLE,       // Compte à rebours en cours avant le prochain check
    PREPARING,  // Zone de gel : Rechargement des fichiers à T-30s
    PENDING,
    RUNNING,
    SYNCED,     // Le registrar a accepté la mise à jour
    ERROR,      // L'appel a échoué : le détail est dans internalData.lastError
    SKIPPED,    // Entrée non suivie (case décochée) : jamais envoyée au registrar
    DESYNC      // Le sous-domaine n'existe plus chez le registrar : le recréer ou le retirer du suivi
}
