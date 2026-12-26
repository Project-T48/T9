package com.projectt48.T9.records;

import java.net.URI;

/**
 * Où prévenir d'un échec. L'adresse d'un webhook suffit à y écrire : c'est un secret, gardé dans la base
 * chiffrée et non dans la configuration, dont les instantanés sont en clair.
 *
 * @param language la langue des messages : ils partent sans session, donc sans compte dont suivre la préférence
 */
public record AlertSetting(String url, String language) {

    /** Ce qui se montre de l'adresse, à l'écran comme dans les journaux. */
    public String host() {
        return URI.create(url).getHost();
    }

    /** Jamais l'adresse entière : un journal ou un message d'erreur la recopierait. */
    @Override
    public String toString() {
        return "AlertSetting[" + host() + "]";
    }
}
