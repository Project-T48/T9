package com.projectt48.T9.records;

import com.projectt48.T9.enums.SyncState;

/**
 * Ce qui est arrivé à une entrée DNS : une adresse posée, une panne qui commence ou qui finit.
 *
 * @param at en millisecondes epoch
 */
public record EntryChange(String idUser, String name, SyncState state, String detail, long at) {
}
