package com.projectt48.T9.context;

import com.projectt48.T10.vaadin.api.VaadinSessionBridge;
import com.vaadin.flow.server.VaadinSession;

import static com.projectt48.T9.context.AccountBootstrap.realmId;

public class I18n {

    /**
     * Récupère la traduction en spécifiant le Bundle cible et la clé.
     */
    public static String translate(Bundle bundle, String key) {
        return com.projectt48.T10.api.Prefs.translate(realmId(), bundle.getNameFile(), key, VaadinSessionBridge.toHttpSession(VaadinSession.getCurrent()));
    }


    // --- L'ENUM INTERNE AVEC SA VALEUR ---
    public enum Bundle {
        general("T9");

        private final String nameFile;

        Bundle(String nameFile) {
            this.nameFile = nameFile;
        }

        public String getNameFile() {
            return nameFile;
        }
    }
}
