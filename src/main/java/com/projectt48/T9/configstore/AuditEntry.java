/*
 *
 */
package com.projectt48.T9.configstore;

import java.io.Serializable;

/**
 * Une ligne du journal d'audit.
 *
 * @param timestamp millisecondes epoch
 * @param actor     identifiant de l'utilisateur, ou {@code system}, {@code boot}, {@code file}…
 * @param action    verbe pointé, {@code config.stage}, {@code snapshot.restore}, {@code app.restart}…
 * @param target    ce sur quoi porte l'action — section, base, service
 * @param details   libre
 */
public record AuditEntry(long timestamp, String actor, String action, String target, String details)
        implements Serializable {

    public AuditEntry {
        if (actor == null || actor.isBlank()) actor = ConfigStore.ACTOR_SYSTEM;
        action = action == null ? "" : StoredText.plain(action);
        target = target == null ? "" : StoredText.plain(target);
        details = details == null ? "" : StoredText.plain(details);
    }
}
