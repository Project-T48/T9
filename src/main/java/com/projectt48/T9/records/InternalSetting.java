package com.projectt48.T9.records;

import java.io.Serializable;

/**
 * Le réglage du serveur.
 *
 * @param address        l'adresse de cette machine sur laquelle T9 répond : {@value #THIS_MACHINE} pour elle
 *                       seule, {@value #EVERY_ADDRESS} pour toutes les machines qui peuvent la joindre
 * @param trustedProxies les adresses des serveurs HTTPS placés devant T9, séparées par des virgules ; vide
 *                       s'il n'y en a pas
 */
public record InternalSetting(int portServer, boolean createService, boolean runServiceInStartupApp,
                              String address, String trustedProxies) implements Serializable {

    public static final String THIS_MACHINE = "127.0.0.1";
    public static final String EVERY_ADDRESS = "0.0.0.0";

    /** Un réglage enregistré avant la 1.7.4 n'a ni adresse, ni serveur HTTPS. */
    public InternalSetting {
        address = address == null || address.isBlank() ? THIS_MACHINE : address.strip();
        trustedProxies = trustedProxies == null ? "" : trustedProxies.strip();
    }

    public static InternalSetting defaults() {
        return new InternalSetting(5080, false, true, THIS_MACHINE, "");
    }
}
