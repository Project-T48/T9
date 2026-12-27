package com.projectt48.T9.records;

import com.projectt48.T9.enums.SyncState;

/**
 * Ce qui est arrivé à une entrée DNS : une adresse posée, une panne qui commence ou qui finit. Ou au compte
 * entier : l'arrêt de ses mises à jour.
 *
 * @param name l'entrée, ou {@link #WHOLE_ACCOUNT}
 * @param at   en millisecondes epoch
 */
public record EntryChange(String idUser, String name, SyncState state, String detail, long at) {

    /** À la place du nom d'une entrée, quand toutes sont concernées. */
    public static final String WHOLE_ACCOUNT = "";
}
