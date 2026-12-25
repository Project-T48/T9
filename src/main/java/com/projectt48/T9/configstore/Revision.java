/*
 *
 */
package com.projectt48.T9.configstore;

import java.io.Serializable;

/**
 * Une entrée du manifeste : qui a écrit quoi, quand, et ce qu'il en est advenu.
 *
 * <p>Le contenu lui-même est dans {@code history/rNNNN.xml} ; {@code sha256} permet de reconnaître,
 * au démarrage, un fichier actif modifié à la main.
 *
 * @param rev       numéro croissant, jamais réemployé dans une section
 * @param timestamp instant de création, en millisecondes epoch
 * @param actor     identifiant de l'utilisateur, ou {@code system}, {@code boot}, {@code file}…
 * @param applyMode la façon dont la révision a été, ou sera, appliquée
 * @param status    état courant
 * @param sha256    empreinte du XML de la révision
 * @param comment   libre ; jamais {@code null}
 */
public record Revision(int rev,
                       long timestamp,
                       String actor,
                       ApplyMode applyMode,
                       RevisionStatus status,
                       String sha256,
                       String comment) implements Serializable {

    public Revision {
        if (actor == null || actor.isBlank()) actor = ConfigStore.ACTOR_SYSTEM;
        if (applyMode == null) applyMode = ApplyMode.HOT;
        if (status == null) status = RevisionStatus.ARCHIVED;
        if (sha256 == null) sha256 = "";
        comment = comment == null ? "" : StoredText.plain(comment);
    }

    public Revision withStatus(RevisionStatus newStatus) {
        return new Revision(rev, timestamp, actor, applyMode, newStatus, sha256, comment);
    }

    public Revision withStatus(RevisionStatus newStatus, String newComment) {
        return new Revision(rev, timestamp, actor, applyMode, newStatus, sha256, newComment);
    }
}
