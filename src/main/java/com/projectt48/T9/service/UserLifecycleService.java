package com.projectt48.T9.service;

import com.projectt48.T10.api.Admin;
import com.projectt48.T10.records.UserSearchResult;
import com.projectt48.T9.context.AccountBootstrap;
import com.projectt48.T9.db.AccountDataBase;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.records.ServiceUser;
import com.projectt48.logFacility.LogAPI;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.projectt48.T9.service.SettingService.getConfigurationSetting;

public class UserLifecycleService {

    private static final UpdateService engine = UpdateService.getInstanceUpdateService();
    private static final String CHANNEL = LogChannel.globalLog.getValue();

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
                Setting setting = getConfigurationSetting(idUser);
                long delay = (long) setting.getUpdateFrequency().getDelay();
                engine.startUserClock(idUser, delay);
                LogAPI.info(CHANNEL, "connexion : " + idUser + " rattaché au moteur DDNS");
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
            Setting setting = getConfigurationSetting(idUser);
            long delay = (long) setting.getUpdateFrequency().getDelay();
            engine.refreshDomains(idUser);
            engine.startUserClock(idUser, delay);
            LogAPI.info(CHANNEL, "service DDNS activé pour " + idUser);
        } else {
            engine.stopUserClock(idUser);
            LogAPI.info(CHANNEL, "service DDNS suspendu pour " + idUser);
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
        engine.startUserClock(idUser, getConfigurationSetting(idUser).getUpdateFrequency().getDelay());
        LogAPI.info(CHANNEL, "compte " + idUser + " réactivé et rattaché au moteur DDNS");
    }

    /**
     * Efface tout ce que T9 garde d'un compte, puis le retire du moteur. La base d'abord : si elle refuse,
     * rien n'a changé et le compte continue comme avant.
     *
     * @throws IllegalStateException si l'effacement échoue
     */
    public static void eraseUser(String idUser) {
        if (idUser == null || idUser.isEmpty()) return;

        final int deleted = new AccountDataBase().deleteAccount(idUser);
        engine.stopUserClock(idUser);
        engine.setActiveDomains(idUser, true, List.of());
        LogAPI.info(CHANNEL, "compte " + idUser + " effacé de T9 : " + deleted + " lignes");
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
