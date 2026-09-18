package com.projectt48.T9.records;

/**
 * De quoi ouvrir la base depuis la console web H2. Porte le mot de passe : ne s'affiche qu'après
 * confirmation, et chaque affichage est journalisé.
 */
public record H2ConnectionInfo(String webUrl, String driver, String jdbcUrl, String user, String password) {
}
