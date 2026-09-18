package com.projectt48.T9.records;

import java.io.Serializable;

/**
 * Les appels aux fournisseurs d'adresse IP publique, section {@code ipProviders}, appliqués à chaud.
 * Le choix des fournisseurs reste un réglage par utilisateur, en base.
 *
 * @param timeoutSeconds délai de connexion et de réponse d'un fournisseur
 * @param userAgent      en-tête {@code User-Agent} envoyé
 */
public record IpProviderSetting(int timeoutSeconds, String userAgent) implements Serializable {

    public IpProviderSetting {
        if (userAgent == null) userAgent = "";
    }

    public static IpProviderSetting defaults() {
        return new IpProviderSetting(3, "Project-t48/T9");
    }
}
