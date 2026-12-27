package com.projectt48.T9.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Les adresses publiques d'un compte le temps d'une mise à jour. Chacune se cherche une fois, quand une entrée
 * en a besoin : l'IPv6 se cherchait à chaque cycle même si personne ne la suivait, et sans IPv6 les trois
 * services d'adresse s'essayaient pour rien.
 */
public final class PublicAddresses {

    private final String idUser;
    private final Map<Boolean, Optional<String>> found = new HashMap<>();

    PublicAddresses(String idUser) {
        this.idUser = idUser;
    }

    /**
     * @return vide si aucun service d'adresse n'a répondu
     * @throws InterruptedException si la recherche a été coupée : ce n'est pas une adresse introuvable
     */
    Optional<String> find(boolean ipv4) throws InterruptedException {
        final Optional<String> known = found.get(ipv4);
        if (known != null) return known;
        final Optional<String> address = Optional.ofNullable(ServiceUtil.publicAddress.apply(idUser, ipv4)).filter(text -> !text.isEmpty());
        if (address.isEmpty() && Thread.currentThread().isInterrupted()) throw new InterruptedException();
        found.put(ipv4, address);
        return address;
    }
}
