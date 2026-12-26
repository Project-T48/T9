package com.projectt48.T9.service;

import com.projectt48.T9.records.ServiceUser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

import com.projectt48.T9.db.ServiceUserDataBase;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class ServiceUserService {
    private static final ServiceUserDataBase repository = new ServiceUserDataBase();

    /**
     * Appelé par le moteur de synchronisation DNS (Horloge)
     */
    public static ArrayList<String> updateAndGetListUserEnable() {
        ArrayList<String> listUserEnable = new ArrayList<>();
        HashMap<String, Long> activeUsersMap = repository.loadAllUserByStatus(UserServiceStatus.userEnabled);

        if (activeUsersMap == null) {
            return listUserEnable;
        }

        long currentEnMs = Instant.now().toEpochMilli();

        for (Map.Entry<String, Long> entry : activeUsersMap.entrySet()) {
            if (currentEnMs >= entry.getValue()) {
                repository.saveOrUpdateUser(entry.getKey(), entry.getValue(), UserServiceStatus.userDisabledDelay);
            } else {
                listUserEnable.add(entry.getKey());
            }
        }
        return listUserEnable;
    }

    /**
     * Déclenché automatiquement lors de la connexion de l'utilisateur
     */
    public static void insertOrUpdateUserToConnect(String idUser) {
        if (idUser == null || idUser.isEmpty()) return;

        UserServiceStatus serviceStatus = repository.loadStatusByUser(idUser);
        long expirationEnMs = OffsetDateTime.now(ZoneOffset.UTC).plusMonths(6).toInstant().toEpochMilli();

        UserServiceStatus newStatus = UserServiceStatus.userEnabled;

        if (UserServiceStatus.userDisabledManual.equals(serviceStatus)) {
            newStatus = serviceStatus;
        }

        repository.saveOrUpdateUser(idUser, expirationEnMs, newStatus);
    }

    /**
     * Ancien interrupteur générique (Toggle ON/OFF)
     */
    public static void insertOrUpdateUserInService(String idUser) {
        if (idUser == null || idUser.isEmpty()) return;

        UserServiceStatus serviceStatus = repository.loadStatusByUser(idUser);
        long expirationEnMs = OffsetDateTime.now(ZoneOffset.UTC).plusMonths(6).toInstant().toEpochMilli();

        if (!UserServiceStatus.userDisabledDelay.equals(serviceStatus)) {
            UserServiceStatus newStatus = UserServiceStatus.userEnabled.equals(serviceStatus)
                    ? UserServiceStatus.userDisabledManual
                    : UserServiceStatus.userEnabled;

            repository.saveOrUpdateUser(idUser, expirationEnMs, newStatus);
        }
    }

    // ==========================================================================
    // NOUVELLES FONCTIONS DE CONTEXTE UTILISATEUR DIRECTES
    // ==========================================================================

    /**
     * Force la mise en pause manuelle du service pour l'utilisateur.
     * Le moteur ignorera cet utilisateur lors des prochains cycles.
     */
    public static void addManualDisable(String idUser) {
        if (idUser == null || idUser.isEmpty()) return;

        // On renouvelle ses 6 mois de sursis d'activité puisqu'il interagit avec l'application
        long expirationEnMs = OffsetDateTime.now(ZoneOffset.UTC).plusMonths(6).toInstant().toEpochMilli();
        repository.saveOrUpdateUser(idUser, expirationEnMs, UserServiceStatus.userDisabledManual);
    }

    /**
     * Supprime la pause manuelle et réactive immédiatement le service de l'utilisateur.
     */
    public static void removeManualDisable(String idUser) {
        if (idUser == null || idUser.isEmpty()) return;

        long expirationEnMs = OffsetDateTime.now(ZoneOffset.UTC).plusMonths(6).toInstant().toEpochMilli();
        repository.saveOrUpdateUser(idUser, expirationEnMs, UserServiceStatus.userEnabled);
    }


    /** Tous les utilisateurs connus du service, tous états confondus, triés par identifiant. */
    public static List<ServiceUser> getAllUsers() {
        final List<ServiceUser> users = new ArrayList<>();
        for (UserServiceStatus status : UserServiceStatus.values()) {
            final HashMap<String, Long> byStatus = repository.loadAllUserByStatus(status);
            if (byStatus == null) continue;
            byStatus.forEach((idUser, expiresAt) -> users.add(new ServiceUser(idUser, status, expiresAt == null ? 0L : expiresAt)));
        }
        users.sort(Comparator.comparing(ServiceUser::idUser));
        return users;
    }

    /** L'inscription d'un compte au service ; vide s'il n'y est pas inscrit. */
    public static Optional<ServiceUser> getUser(String idUser) {
        return getAllUsers().stream().filter(user -> user.idUser().equals(idUser)).findFirst();
    }

    public static UserServiceStatus getUserStatus(String idUser) {
        if (idUser == null || idUser.isEmpty()) return null;
        return repository.loadStatusByUser(idUser);
    }
}