package com.projectt48.T9.functions;

import com.projectt48.T9.enums.Length;

import java.security.SecureRandom;

public class IdUtil {

    // Centralisation des listes de caractères pour plus de clarté
    private static final String ALPHANUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZazertyuiopqsdfghjklmwxcvbn0123456789";
    private static final String NUMERIC = "0123456789";
    private static final String HEXADECIMAL = "0123456789abcdef";

    // Caractères lisibles (sans O, 0, I, l, 1 qui se ressemblent visuellement)
    private static final String READABLE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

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

    /**
     * Génère un ID composé UNIQUEMENT de chiffres (Ex: Codes OTP, jetons de validation courts).
     */
    public static String generateNumeric(Length length) {
        StringBuilder salt = new StringBuilder();
        while (salt.length() < length.getValue()) {
            salt.append(NUMERIC.charAt(secureRnd.nextInt(NUMERIC.length())));
        }
        return salt.toString();
    }

    /**
     * Génère un ID au format Hexadécimal (0-9, a-f).
     * Très utile pour les identifiants système ou pour simuler des morceaux de hashes.
     */
    public static String generateHex(Length length) {
        StringBuilder salt = new StringBuilder();
        while (salt.length() < length.getValue()) {
            salt.append(HEXADECIMAL.charAt(secureRnd.nextInt(HEXADECIMAL.length())));
        }
        return salt.toString();
    }

    /**
     * Génère un token cryptographiquement sûr et SANS confusion visuelle.
     * Idéal pour ton système 'userRescueKey' : l'utilisateur ne confondra pas un 'O' et un '0'.
     */
    public static String generateSecureRescueKey(Length length) {
        StringBuilder salt = new StringBuilder();
        while (salt.length() < length.getValue()) {
            salt.append(READABLE_CHARS.charAt(secureRnd.nextInt(READABLE_CHARS.length())));
        }
        return salt.toString();
    }
}