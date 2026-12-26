package com.projectt48.T9.records;

import com.projectt48.T9.enums.SyncState;

import java.util.List;

/**
 * L'état de toutes les entrées DNS, tous utilisateurs confondus.
 *
 * @param followed    entrées que le moteur met à jour
 * @param ignored     entrées dont la case de suivi est décochée
 * @param lastSuccess dernière mise à jour acceptée par un registrar, en millisecondes epoch ; 0 si aucune
 * @param failing     entrées suivies en erreur ou absentes chez le registrar, la plus récente d'abord
 */
public record DnsSummary(int followed, int ignored, long lastSuccess, List<Failing> failing) {

    public record Failing(String idUser, String name, SyncState state, String error) {
    }
}
