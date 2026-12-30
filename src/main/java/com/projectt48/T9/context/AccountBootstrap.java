/*
 *
 */
package com.projectt48.T9.context;

import com.projectt48.T10.api.Events;
import com.projectt48.T10.api.RealmRegister;
import com.projectt48.T10.vaadin.api.VaadinMenu;
import com.projectt48.T10.vaadin.api.VaadinTheme;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.service.UserLifecycleService;
import com.projectt48.T9.view.part.AccountExportPopup;
import com.projectt48.logFacility.LogAPI;

import java.util.concurrent.atomic.AtomicBoolean;

public final class AccountBootstrap {

    private static final AtomicBoolean ACCOUNT_HOOKS = new AtomicBoolean();

    /**
     * Faux après l'arrêt de l'application : les écouteurs enregistrés auprès de T10 ne font alors plus rien.
     */
    private static volatile boolean accountHooksActive;

    private AccountBootstrap() {
    }

    public static void register() {
        // l'instance et le nom du realm sont déclarés par sa classe
        new RealmRegister().realm(T9.class).register();
        // le menu des comptes est dans l'en-tête de T9, sur ses pages et sur celles de T10
        VaadinMenu.setAutomaticPlacement(false);
        // sur un téléphone, quatre boutons recouvrent le nom de T9 : « Mon compte » garde ces deux choix
        VaadinTheme.setCompactToggleInMenu(false);
        VaadinTheme.setAccentPickerInMenu(false);

        // une connexion au realm T9 inscrit l'utilisateur au service DDNS, ou prolonge son
        // activation, et le rattache au moteur s'il est actif. Enregistré une seule fois : la liste
        // des écouteurs de T10 est globale au processus
        accountHooksActive = true;
        if (ACCOUNT_HOOKS.compareAndSet(false, true)) {
            Events.onLoginSuccess((loginRealm, user) -> {
                if (!accountHooksActive || !realmId().equals(loginRealm) || user == null) return;
                try {
                    UserLifecycleService.registerUserOnLogin(user.idUser());
                } catch (RuntimeException e) {
                    // base illisible : la connexion aboutit quand même, l'inscription sera retentée à la suivante
                    LogAPI.errorFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "inscription au service DDNS de " + user.idUser() + " en échec", e);
                }
            });
            // un compte effacé dans T10 l'est aussi ici : son jeton restait en base, et le moteur
            // continuait de mettre ses domaines à jour. T10 attend la réponse ; une exception refuse
            // l'effacement, qui reste alors à refaire à la connexion suivante
            Events.onAccountErasureRequested((erasedRealm, idUser) -> {
                if (accountHooksActive && realmId().equals(erasedRealm)) UserLifecycleService.eraseUser(idUser);
            });
            // T10 produit son export et laisse à l'application le soin de remettre le sien
            Events.onDataExportRequested((exportedRealm, idUser) -> {
                if (accountHooksActive && realmId().equals(exportedRealm)) AccountExportPopup.offer(idUser);
            });
        }

        LogAPI.infoFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(),
                "T10 enregistré — realm " + realmId());
    }

    /**
     * Rend inertes les écouteurs enregistrés auprès de T10.
     *
     * <p>T10 n'offre pas de retrait d'écouteur : en redéploiement WAR, ceux de l'application arrêtée
     * restent dans sa liste. Ils ne traitent plus rien — sans quoi chaque connexion serait traitée deux
     * fois, dont une par l'application arrêtée — mais leur classe reste chargée jusqu'à l'arrêt de la
     * machine virtuelle.
     */
    public static void unregister() {
        accountHooksActive = false;
    }

    /**
     * Identifiant du realm des comptes T9, tel qu'attendu par {@code Auth} et {@code Accounts}.
     */
    public static String realmId() {
        return T9.class.getSimpleName();
    }
}
