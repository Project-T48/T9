/*
 *
 */
package com.projectt48.T9.configstore;

import java.util.ArrayList;
import java.util.List;

/**
 * Le passage au démarrage : reconnaître les fichiers modifiés à la main, puis promouvoir tout ce qui
 * attendait.
 *
 * <p>À appeler une fois, avant que quoi que ce soit ne lise la configuration — sans quoi une partie
 * du démarrage tournerait sur l'ancienne valeur et le reste sur la nouvelle. Une section en échec
 * n'arrête pas les autres : l'application démarre sur ses valeurs actives et le rapport dit ce qui
 * n'a pas été appliqué.
 */
public final class BootPromoter {

    private BootPromoter() {
    }

    public static BootReport run(ConfigStore store) {
        final List<String> promoted = new ArrayList<>();
        final List<String> failed = new ArrayList<>();
        final List<String> adopted = new ArrayList<>();
        final List<String> errors = new ArrayList<>();

        for (ConfigSection<?> section : store.sections()) {
            try {
                for (Revision revision : store.adoptExternalChanges(section)) {
                    adopted.add(section.id() + " r" + revision.rev() + " " + revision.status());
                }
                final PromotionResult result = store.promote(section, ConfigStore.ACTOR_BOOT);
                switch (result.outcome()) {
                    case PROMOTED -> promoted.add(section.id() + " r" + result.rev());
                    case FAILED -> failed.add(section.id() + " r" + result.rev() + " : " + result.error());
                    case NONE -> {
                    }
                }
            } catch (RuntimeException e) {
                errors.add(section.id() + " : " + e.getMessage());
            }
        }

        final BootReport report = new BootReport(System.currentTimeMillis(), promoted, failed, adopted, errors);
        store.recordBootReport(report);
        return report;
    }
}
