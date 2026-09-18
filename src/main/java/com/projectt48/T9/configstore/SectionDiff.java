/*
 *
 */
package com.projectt48.T9.configstore;

/**
 * Ce qu'une restauration d'instantané ferait, ou a fait, à une section.
 *
 * @param currentXml  la valeur active, normalisée ; {@code null} si la section n'a pas de fichier actif
 * @param incomingXml la valeur de l'instantané, normalisée ; {@code null} si illisible
 * @param error       la raison d'un {@link Kind#INVALID} ou {@link Kind#UNKNOWN} ; vide sinon
 */
public record SectionDiff(String id, Kind kind, ApplyMode mode, String currentXml, String incomingXml, String error) {

    public enum Kind {
        /** Identique à l'actif : rien à faire. */
        UNCHANGED,
        /** Différent de l'actif. */
        CHANGED,
        /** La section n'a pas encore de fichier actif. */
        ADDED,
        /** Section inconnue de cette version de l'application : ignorée. */
        UNKNOWN,
        /** Illisible ou refusée par la validation : ignorée. */
        INVALID
    }

    public SectionDiff {
        if (error == null) error = "";
    }

    public boolean applicable() {
        return kind == Kind.CHANGED || kind == Kind.ADDED;
    }
}
