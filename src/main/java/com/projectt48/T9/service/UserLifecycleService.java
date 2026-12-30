package com.projectt48.T9.service;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.projectt48.T10.api.Accounts;
import com.projectt48.T10.api.Admin;
import com.projectt48.T10.records.UserSearchResult;
import com.projectt48.T9.context.AccountBootstrap;
import com.projectt48.T9.db.AccountDataBase;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.functions.T9Version;
import com.projectt48.T9.records.ServiceUser;
import com.projectt48.logFacility.LogAPI;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.stream.Collectors;

import static com.projectt48.T9.service.SettingService.getConfigurationSetting;

public class UserLifecycleService {

    private static final UpdateService engine = UpdateService.getInstanceUpdateService();
    private static final String CHANNEL = LogChannel.globalLog.getValue();
    private static final Gson READABLE = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /**
     * Appelé à chaque connexion d'un utilisateur au realm T9.
     */
    public static void registerUserOnLogin(String idUser) {
        if (idUser == null || idUser.isEmpty()) return;

        // 1. Sauvegarde l'activité en BDD (prolongation de 6 mois)
        ServiceUserService.insertOrUpdateUserToConnect(idUser);

        // 2. Si le compte est actif, on s'assure qu'il est injecté à chaud dans l'horloge
        UserServiceStatus status = ServiceUserService.getUserStatus(idUser);
        if (UserServiceStatus.userEnabled.equals(status)) {
            engine.refreshDomains(idUser);
            if (!engine.isUserClockTracking(idUser)) {
                engine.startUserClock(idUser, getConfigurationSetting(idUser));
                LogAPI.infoFor(LogChannel.APPLICATION, CHANNEL, "connexion : " + idUser + " rattaché au moteur DDNS");
            }
        }
    }

    public static void toggleUserServiceLive(String idUser) {
        if (idUser == null || idUser.isEmpty()) return;

        // 1. Modifie le statut en BDD (Active ou met en pause manuelle)
        ServiceUserService.insertOrUpdateUserInService(idUser);

        // 2. Aligne la mémoire du moteur immédiatement
        UserServiceStatus newStatus = ServiceUserService.getUserStatus(idUser);

        if (UserServiceStatus.userEnabled.equals(newStatus)) {
            engine.refreshDomains(idUser);
            engine.startUserClock(idUser, getConfigurationSetting(idUser));
            LogAPI.infoFor(LogChannel.APPLICATION, CHANNEL, "service DDNS activé pour " + idUser);
        } else {
            engine.stopUserClock(idUser);
            LogAPI.infoFor(LogChannel.APPLICATION, CHANNEL, "service DDNS suspendu pour " + idUser);
        }
    }

    /**
     * Réactive un compte expiré pour une nouvelle période et le rattache au moteur sur-le-champ. Il ne
     * rejoignait le moteur qu'au redémarrage suivant de celui-ci.
     */
    public static void reactivate(String idUser) {
        if (idUser == null || idUser.isEmpty()) return;

        ServiceUserService.removeManualDisable(idUser);
        engine.refreshDomains(idUser);
        engine.startUserClock(idUser, getConfigurationSetting(idUser));
        LogAPI.infoFor(LogChannel.APPLICATION, CHANNEL, "compte " + idUser + " réactivé et rattaché au moteur DDNS");
    }

    /**
     * Efface tout ce que T9 garde d'un compte et le retire du moteur, une fois terminé ce que celui-ci faisait
     * pour lui.
     *
     * @throws IllegalStateException si l'effacement échoue ; rien n'a alors changé et le compte continue comme avant
     */
    public static void eraseUser(String idUser) {
        if (idUser == null || idUser.isEmpty()) return;

        final int deleted = engine.forget(idUser, () -> new AccountDataBase().deleteAccount(idUser));
        LogAPI.infoFor(LogChannel.APPLICATION, CHANNEL, "compte " + idUser + " effacé de T9 : " + deleted + " lignes");
    }

    /**
     * Tout ce que T9 garde d'un compte, en JSON, pour son titulaire.
     *
     * @throws RuntimeException si une donnée est illisible — jamais un export incomplet à la place
     */
    public static String exportUser(String idUser) {
        final JsonObject export = new JsonObject();
        export.addProperty("application", AccountBootstrap.realmId());
        export.addProperty("version", T9Version.version());
        export.addProperty("exportedAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        export.addProperty("idUser", idUser);
        export.add("data", new AccountDataBase().readAccount(idUser));
        return READABLE.toJson(export);
    }

    /** Le nom du compte dans T10 ; son identifiant si T10 ne le connaît pas ou ne répond pas. */
    public static String username(String idUser) {
        try {
            return Accounts.getUsername(AccountBootstrap.realmId(), idUser);
        } catch (RuntimeException unavailable) {
            return idUser;
        }
    }

    /**
     * Les utilisateurs du service que T10 ne connaît pas : leur compte a été effacé avant que T9 n'écoute
     * les effacements, et leurs données sont restées.
     *
     * @throws RuntimeException si T10 ne peut pas répondre — une panne ne fait jamais passer un compte pour
     *                          inconnu
     */
    public static Set<String> usersWithoutAccount() {
        final Set<String> accounts = Admin.searchUsers(AccountBootstrap.realmId(), null, "", Integer.MAX_VALUE).stream()
                .map(UserSearchResult::idUser)
                .collect(Collectors.toSet());
        return ServiceUserService.getAllUsers().stream()
                .map(ServiceUser::idUser)
                .filter(idUser -> !accounts.contains(idUser))
                .collect(Collectors.toSet());
    }

    /**
     * Efface les données d'un utilisateur que T10 ne connaît pas. La question lui est reposée ici : l'écran
     * qui demande l'effacement peut dater.
     *
     * @throws RuntimeException si le compte existe, si T10 ne peut pas répondre ou si l'effacement échoue ;
     *                          rien n'est alors effacé
     */
    public static void eraseUserWithoutAccount(String idUser) {
        if (!usersWithoutAccount().contains(idUser)) {
            throw new IllegalStateException(idUser + " a un compte dans T10 : c'est là qu'il s'efface");
        }
        eraseUser(idUser);
    }
}
