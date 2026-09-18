package com.projectt48.T9.context;

import com.projectt48.T10.api.Accounts;
import com.projectt48.T10.context.SecurityContext;
import com.projectt48.T10.functions.VaadinSessionBridge;
import com.projectt48.T10.records.PublicUserInfo;
import com.projectt48.T9.realm.T9;
import jakarta.servlet.http.HttpSession;

/**
 * Identité de l'utilisateur courant, déléguée à T10.
 * <p>
 * T9 avait son propre système de comptes ; T10 le remplace. Plutôt que de réécrire les dix-huit
 * appels dispersés dans les six vues, cette classe conserve la signature qu'elles utilisent déjà
 * et traduit vers {@link SecurityContext}. Tout le couplage à T10 tient donc en un fichier : le
 * jour où son API bouge, il n'y a qu'ici à toucher.
 *
 * <h2>Ce qui compte comme « connecté »</h2>
 * {@code SecurityContext.getUser()} renvoie l'utilisateur dès qu'il est <b>désigné</b>, y compris
 * pendant l'attente du second facteur : {@code setAwaiting2Fa} le pose avant que
 * l'authentification ne soit acquise. S'en contenter laisserait un utilisateur au milieu de sa
 * 2FA lire ses configurations DNS et ses enregistrements. {@link #getUser} exige donc
 * {@code isAuthenticated()}, et rend {@code null} dans tous les autres cas.
 * <p>
 * L'identité vient du royaume authentifié, et non de
 * {@code SecurityContext.getSharedUserId(...)} : ce dernier est un partage inter-royaumes que T10
 * documente comme réservé au confort (thème, langue) et explicitement <b>pas</b> comme un contrôle
 * d'authentification. Or T9 s'en sert pour cloisonner des données par utilisateur.
 *
 * <h2>Aucune exception propagée</h2>
 * Les deux méthodes rendent {@code null} là où T10 lèverait — hors contexte de requête Vaadin,
 * session invalidée, royaume indéterminable. C'est ce qu'attendent les appelants qui testent déjà
 * la nullité ({@code infrastructureErrorPanel}) ; les autres présument un utilisateur connecté et
 * échoueront sur un {@code null}, exactement comme ils le faisaient avant.
 */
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
