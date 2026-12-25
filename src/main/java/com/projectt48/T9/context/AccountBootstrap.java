/*
 *
 */
package com.projectt48.T9.context;

import com.projectt48.T10.api.Events;
import com.projectt48.T10.api.RealmRegister;
import com.projectt48.T10.records.AppConfig;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.service.UserLifecycleService;
import com.projectt48.logFacility.LogAPI;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public final class AccountBootstrap {

    /**
     * Nom affiché par les écrans T10 (connexion, panel d'administration).
     */
    private static final String APP_NAME = "T9";

    private static final AtomicBoolean LOGIN_HOOK = new AtomicBoolean();

    /**
     * Faux après l'arrêt de l'application : l'écouteur enregistré auprès de T10 ne fait alors plus rien.
     */
    private static volatile boolean loginHookActive;

    private AccountBootstrap() {
    }

    public static void register() {
        new RealmRegister()
                .appPref(new AppConfig(T9.class)
                        .withAppName(APP_NAME)
                        .withDefaultRealm(new T9().getRealmId().toLowerCase(Locale.ROOT)))
                .register();

        // une connexion au realm T9 inscrit l'utilisateur au service DDNS, ou prolonge son
        // activation, et le rattache au moteur s'il est actif. Enregistré une seule fois : la liste
        // des écouteurs de T10 est globale au processus
        loginHookActive = true;
        if (LOGIN_HOOK.compareAndSet(false, true)) {
            Events.onLoginSuccess((loginRealm, user) -> {
                if (!loginHookActive || !realmId().equals(loginRealm) || user == null) return;
                try {
                    UserLifecycleService.registerUserOnLogin(user.idUser());
                } catch (RuntimeException e) {
                    // base illisible : la connexion aboutit quand même, l'inscription sera retentée à la suivante
                    LogAPI.error(LogChannel.globalLog.getValue(), "inscription au service DDNS de " + user.idUser() + " en échec", e);
                }
            });
        }

        LogAPI.info(LogChannel.globalLog.getValue(),
                "T10 enregistré — realm " + realmId());
    }

    /**
     * Rend inerte l'écouteur de connexion enregistré auprès de T10.
     *
     * <p>T10 n'offre pas de retrait d'écouteur : en redéploiement WAR, celui de l'application arrêtée
     * reste dans sa liste. Il ne traite plus aucune connexion — sans quoi chaque connexion serait
     * traitée deux fois, dont une par l'application arrêtée — mais sa classe reste chargée jusqu'à
     * l'arrêt de la machine virtuelle.
     */
    public static void unregister() {
        loginHookActive = false;
    }

    /**
     * Identifiant du realm des comptes T9, tel qu'attendu par {@code Auth} et {@code Accounts}.
     */
    public static String realmId() {
        return T9.class.getSimpleName();
    }
}
