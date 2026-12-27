package com.projectt48.T9.functions;

import com.projectt48.T9.enums.Length;

import java.security.SecureRandom;

public class IdUtil {

    private static final String ALPHANUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZazertyuiopqsdfghjklmwxcvbn0123456789";

    // Un seul SecureRandom réutilisable pour les fonctions de sécurité (évite les failles de prédictibilité)
    private static final SecureRandom secureRnd = new SecureRandom();

    /**
     * Générateur d'origine : Alphanumérique classique avec tirets tous les 5 caractères.
     */
    public static String generate(Length length) {
        int nb = 5;
        StringBuilder salt = new StringBuilder();
        // SecureRandom et non Random : ce générateur fabrique aussi le mot de passe de la base H2, qu'un
        // Random — graine dérivée de l'horloge — rendait prévisible
        while (salt.length() < length.getValue()) {
            if (salt.length() == nb && length.getValue() > nb + 1) {
                salt.append("-");
                nb = nb + 5;
            } else {
                salt.append(ALPHANUMERIC.charAt(secureRnd.nextInt(ALPHANUMERIC.length())));
            }
        }
        return salt.toString();
    }
}
