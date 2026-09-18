package com.projectt48.T9.service;

import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.model.Setting;
import com.projectt48.logFacility.LogAPI;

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
}
