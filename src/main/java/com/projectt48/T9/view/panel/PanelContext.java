/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.configstore.ConfigSection;
import com.projectt48.T9.configstore.ConfigStore;
import com.projectt48.T9.configstore.ConfigStoreException;
import com.projectt48.T9.configstore.RestartCoordinator;
import com.projectt48.T9.configstore.SnapshotService;

import com.projectt48.vaadinUi.components.rules.Rules;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.QueryParameters;

import java.io.Serializable;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Ce qu'un écran d'exploitation reçoit de l'application : son socle de configuration, la langue de
 * la session, l'utilisateur, et les gestes propres à l'application.
 *
 * <p>Les écrans de {@code view.panel} ne connaissent que ceci : ils sont repris tels quels d'une
 * application à l'autre.
 *
 * @param translator   clé → texte, dans la langue de la session
 * @param actor        l'utilisateur à inscrire dans les révisions et l'audit
 * @param names        identifiant → nom lisible : comptes, sections, auteurs et cibles de l'audit
 * @param redeploy     le redéploiement de l'application ; {@code null} si elle n'en a pas
 * @param logChannels  les canaux de journal consultables
 * @param forOperators l'écran est réservé à qui exploite l'application ; faux pour l'espace d'un titulaire,
 *                     qui n'a pas à lire les détails de la base ni les gestes d'un administrateur
 * @param choices      ce que l'adresse de la page dit déjà choisi : un compte, un domaine
 */
public record PanelContext(ConfigStore store,
                           SnapshotService snapshots,
                           RestartCoordinator restart,
                           Function<String, String> translator,
                           Supplier<String> actor,
                           Function<String, String> names,
                           Runnable redeploy,
                           List<String> logChannels,
                           boolean forOperators,
                           QueryParameters choices) {

    private static final System.Logger LOG = System.getLogger(PanelContext.class.getName());
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    public PanelContext {
        logChannels = logChannels == null ? List.of() : List.copyOf(logChannels);
    }

    /** Le même contexte, pour une page ouverte avec ces choix. */
    public PanelContext with(QueryParameters choices) {
        return new PanelContext(store, snapshots, restart, translator, actor, names, redeploy, logChannels, forOperators, choices);
    }

    /**
     * Ce qu'une liste montre à l'ouverture : le choix gardé dans l'adresse, sinon le premier. Une adresse
     * s'écrit à la main : ce qu'elle nomme n'est retenu que parmi ce que la page propose déjà.
     */
    public Optional<String> opening(String name, Collection<String> offered) {
        return choices.getSingleParameter(name).filter(offered::contains).or(() -> offered.stream().findFirst());
    }

    /**
     * Garde ces choix, et eux seuls, dans l'adresse de la page : ils survivent à une actualisation et se mettent
     * en favori. L'entrée de l'historique est remplacée : « Précédent » ne repasse pas par chaque choix.
     */
    public static void keep(Map<String, String> choices) {
        final UI ui = UI.getCurrent();
        ui.getPage().getHistory().replaceState(null, new Location(ui.getActiveViewLocation().getPath(), QueryParameters.simple(choices)));
    }

    public String translate(String key) {
        return translator.apply(key);
    }

    /** « Libellé : valeur », ponctué comme dans la langue de la session. */
    public String line(String key, Object value) {
        return translate("UiLabelValue").formatted(translate(key), value);
    }

    /** Le titre d'une partie de page, de second niveau : le centre a déjà le sien, seul du premier. */
    public Component title(String key) {
        return new Rules().createTitle(translate(key), 2);
    }

    /** Le texte d'une clé, ou {@code fallback} si elle n'en a pas : T10 rend alors {@code [fichier: clé]}. */
    public String translateOr(String key, String fallback) {
        final String text = translate(key);
        return text.endsWith(key + "]") ? fallback : text;
    }

    /** Le texte d'une valeur d'énumération, sous {@code <énumération>_<valeur>}. */
    public String label(Enum<?> value) {
        return translate(value.getDeclaringClass().getSimpleName() + "_" + value.name());
    }

    /** Le nom lisible d'un identifiant ; les données, elles, gardent l'identifiant. */
    public String name(String id) {
        return names.apply(id);
    }

    /**
     * Un tableau haut comme les lignes de sa page — 420 px par défaut, même pour une ligne — et dont les
     * textes sont dans la langue de la session : ceux de vaadinUi sont en anglais.
     */
    public <T> GridTable<T> table() {
        return new GridTable<T>()
                .setLabel(GridTable.LABEL_PAGE, translate("UiTablePage"))
                .setLabel(GridTable.LABEL_SEARCH, translate("UiTableSearch"))
                .setLabel(GridTable.LABEL_PAGE_SIZE, translate("UiTablePageSize"))
                .setLabel(GridTable.LABEL_ALL_ROWS, translate("UiTableAllRows"))
                .setLabel(GridTable.LABEL_SHOW_TILES, translate("UiTableShowTiles"))
                .setLabel(GridTable.LABEL_SHOW_TABLE, translate("UiTableShowTable"))
                .setAutoHeight(true);
    }

    public String currentActor() {
        return actor.get();
    }

    public Optional<Runnable> redeployAction() {
        return Optional.ofNullable(redeploy);
    }

    public void audit(String action, String target, String details) {
        if (store.audit() != null) store.audit().record(currentActor(), action, target, details);
    }

    /**
     * Exécute un geste d'exploitation ; un refus ou une panne s'affichent au lieu de faire tomber
     * l'écran.
     */
    public void attempt(Runnable action) {
        try {
            action.run();
        } catch (ConfigStoreException refused) {
            PanelDialogs.notify(line("CsActionFailed", refused.getMessage()), false);
        } catch (RuntimeException failure) {
            LOG.log(System.Logger.Level.WARNING, "geste d'exploitation en échec", failure);
            PanelDialogs.notify(line("CsActionFailed", reason(failure)), false);
        }
    }

    /**
     * Ce qu'un écran dit d'une panne. L'erreur d'une base de données contient la requête : elle ne s'affiche
     * qu'à l'exploitant, le journal la garde pour les autres.
     */
    public String reason(Throwable failure) {
        final String message = failure.getMessage();
        if (forOperators || message == null) return message;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException && cause.getMessage() != null && message.contains(cause.getMessage())) {
                return translate("CsStoreUnavailable");
            }
        }
        return message;
    }

    /** Demande confirmation, puis le redémarrage supervisé. */
    public void confirmRestart() {
        PanelDialogs.confirm(this, translate("CsRestart"), translate("CsRestartConfirm"), () -> {
            final boolean accepted = restart.requestRestart(currentActor(), "console", Duration.ofSeconds(3));
            PanelDialogs.notify(translate(accepted ? "CsRestartRequested" : "CsRestartRefused"), accepted);
        });
    }

    /**
     * Enregistre une section selon son mode : déposée pour le prochain démarrage, activée à chaud, ou
     * activée puis redéployée après confirmation.
     */
    public <T extends Serializable> void save(ConfigSection<T> section, T value) {
        final Runnable write = () -> {
            store.write(section, value, section.mode(), currentActor(), "console");
            if (section.mode() == ApplyMode.REDEPLOY) redeployAction().ifPresent(Runnable::run);
            PanelDialogs.notify(translate(section.mode() == ApplyMode.RESTART ? "CsSavedPending" : "CsSaved"), true);
        };
        if (section.mode() == ApplyMode.REDEPLOY && redeploy != null) {
            PanelDialogs.confirm(this, translate("CsRedeploy"), translate("CsRedeployConfirm"), write);
        } else {
            attempt(write);
        }
    }

    public static String formatTime(long epochMillis) {
        return DATE_TIME.format(Instant.ofEpochMilli(epochMillis));
    }

    /** {@code hh:mm:ss}, les heures sans limite. */
    public static String formatDuration(long seconds) {
        final Duration duration = Duration.ofSeconds(Math.max(0, seconds));
        return String.format("%02d:%02d:%02d", duration.toHours(), duration.toMinutesPart(), duration.toSecondsPart());
    }
}
