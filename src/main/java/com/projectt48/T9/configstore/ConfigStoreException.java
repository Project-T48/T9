/*
 *
 */
package com.projectt48.T9.configstore;

/**
 * Une écriture de configuration qui n'a pas eu lieu : valeur refusée, révision introuvable, disque
 * en échec. Rien n'est écrit à moitié — l'exception laisse l'actif, l'attente et le manifeste dans
 * leur état précédent, à l'historique près.
 */
public class ConfigStoreException extends RuntimeException {

    public ConfigStoreException(String message) {
        super(message);
    }

    public ConfigStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}
