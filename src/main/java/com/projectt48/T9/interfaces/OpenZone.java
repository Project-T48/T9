package com.projectt48.T9.interfaces;

import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.DnsUpdateResult;

/**
 * La zone d'un registrar pendant que ses entrées suivies se mettent à jour, l'une après l'autre. Elle se lit
 * une fois pour toutes, à la première entrée.
 */
@FunctionalInterface
public interface OpenZone {

    /**
     * Applique les adresses courantes à une entrée.
     *
     * @return mise à jour, inchangé, ou échec et sa raison — un refus du registrar n'est jamais une réussite
     */
    DnsUpdateResult update(DnsEntry entry) throws Exception;
}
