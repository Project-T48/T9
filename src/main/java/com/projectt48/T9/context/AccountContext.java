package com.projectt48.T9.context;

import com.projectt48.T10.api.Accounts;
import com.projectt48.T10.records.PublicUserInfo;
import com.projectt48.T10.vaadin.api.VaadinSessionBridge;
import com.projectt48.T9.realm.T9;
import jakarta.servlet.http.HttpSession;

public final class AccountContext {

    private AccountContext() {
        // Classe utilitaire
    }

    /**
     * La {@code HttpSession} sous-jacente à la session Vaadin courante.
     *
     * @return la session, ou {@code null} hors d'un contexte de requête Vaadin
     */
    public static HttpSession getRawSession() {
        try {
            return VaadinSessionBridge.currentHttpSession();
        } catch (IllegalStateException e) {
            return null;
        }
    }

    /**
     * L'utilisateur authentifié de cette session.
     *
     * @param session la session, telle que rendue par {@link #getRawSession()}
     * @return l'utilisateur, ou {@code null} si la session est absente, si aucun royaume n'est
     * authentifié, ou si l'authentification est encore en attente du second facteur
     */
    public static String getIdUser(HttpSession session) {
        return Accounts.getCurrentUser(new T9().getRealmId(), session).map(PublicUserInfo::idUser).orElse(null);

    }
}
