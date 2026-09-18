package com.projectt48.T9.records;

import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;

/**
 * Un utilisateur du service DDNS : son état et l'échéance de son activation.
 *
 * @param expiresAt millisecondes epoch ; 0 si inconnue
 */
public record ServiceUser(String idUser, UserServiceStatus status, long expiresAt) {
}
