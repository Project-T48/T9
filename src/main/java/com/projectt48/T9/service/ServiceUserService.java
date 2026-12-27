package com.projectt48.T9.service;

import com.projectt48.T9.records.ServiceUser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

import com.projectt48.T9.db.ServiceUserDataBase;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.logFacility.LogAPI;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Optional;

public class ServiceUserService {
    private static final ServiceUserDataBase repository = new ServiceUserDataBase();

    /** Un compte s'arrête six mois après sa dernière connexion ; T9 l'annonce à partir d'ici, puis une seconde fois. */
    public static final Duration EXPIRES_SOON = Duration.ofDays(30);
    private static final Duration EXPIRES_VERY_SOON = Duration.ofDays(7);

    /**
     * Appelé par le moteur de synchronisation DNS (Horloge)
     *
     * @throws IllegalStateException si la base ne peut pas les donner
     */
    public static ArrayList<String> updateAndGetListUserEnable() {
        return updateAndGetListUserEnable(Instant.now().toEpochMilli());
    }

    /**
     * Les comptes actifs. Ceux dont l'échéance est passée s'arrêtent ici, et une alerte part pour eux comme pour
     * ceux qui en approchent : T9 est fait pour qu'on l'oublie, et rien ne disait qu'il s'arrêtait.
     */
    static ArrayList<String> updateAndGetListUserEnable(long now) {
        final ArrayList<String> enabled = new ArrayList<>();
        final List<ServiceUser> expiring = new ArrayList<>();
        final List<ServiceUser> stopped = new ArrayList<>();
        repository.loadAllUserByStatus(UserServiceStatus.userEnabled).forEach((idUser, expiresAt) -> {
            try {
                if (now >= expiresAt && repository.stopExpired(idUser, now)) {
                    LogAPI.info(LogChannel.globalLog.getValue(), "compte " + idUser + " arrêté : aucune connexion depuis six mois");
                    stopped.add(new ServiceUser(idUser, UserServiceStatus.userDisabledDelay, expiresAt));
                    return;
                }
                final long notice = noticeDue(expiresAt, now);
                if (now < expiresAt && notice > 0 && repository.markNotice(idUser, expiresAt, notice)) {
                    expiring.add(new ServiceUser(idUser, UserServiceStatus.userEnabled, expiresAt));
                }
            } catch (IllegalStateException e) {
                // il reste actif jusqu'au cycle suivant, qui réessaiera
                LogAPI.error(LogChannel.globalLog.getValue(), "échéance de " + idUser + " non traitée", e);
            }
            enabled.add(idUser);
        });
        AlertService.accountsExpiring(expiring, stopped);
        return enabled;
    }

    /** Le dernier palier d'annonce passé ; 0 si l'échéance est encore loin. */
    private static long noticeDue(long expiresAt, long now) {
        final long last = expiresAt - EXPIRES_VERY_SOON.toMillis();
        final long first = expiresAt - EXPIRES_SOON.toMillis();
        return now >= last ? last : now >= first ? first : 0;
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