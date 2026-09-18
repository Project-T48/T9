package com.projectt48.T9.records;

import java.io.Serializable;

/**
 * La console web H2, section {@code h2Console}, appliquée à chaud : une console ouverte redémarre
 * avec les nouvelles valeurs.
 *
 * @param port        port d'écoute de la console
 * @param allowOthers accepter les connexions d'autres machines. Faux par défaut : la console donne
 *                    accès à toute la base, jetons de registrar compris
 */
public record H2ConsoleSetting(int port, boolean allowOthers) implements Serializable {

    public static H2ConsoleSetting defaults() {
        return new H2ConsoleSetting(8082, false);
    }
}
