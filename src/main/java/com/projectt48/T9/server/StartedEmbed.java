package com.projectt48.T9.server;

import com.projectt48.T9.interfaces.Server;
import com.projectt48.T9.service.T9ConfigStore;

/** T9 lui-même, sans personne pour le relancer : un service lance {@link Main}, qui lance cette classe. */
public class StartedEmbed {

    /**
     * Deux arguments facultatifs, qui l'emportent sur le réglage : le port, puis l'adresse d'écoute.
     *
     * <p>Public : une méthode {@code main} non publique ne se lance que sur Java 25 et au-delà, et le
     * superviseur comme les descripteurs de service lancent cette classe.
     */
    public static void main(String[] args) {
        // avant toute lecture de la configuration : TomcatServer y lit son adresse et son port, et une
        // révision en attente doit être promue avant
        T9ConfigStore.boot();

        Server app = new TomcatServer();
        app.run(args);
    }
}
