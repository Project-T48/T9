package com.projectt48.T9.service;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.configstore.ConfigStoreException;
import com.projectt48.T9.configstore.Revision;
import com.projectt48.T9.records.InternalSetting;

/**
 * Le réglage interne du serveur — port, options de service — porté par la section {@code server}
 * du socle de configuration.
 *
 * <p>La lecture n'écrit pas : une section absente sert ses valeurs par défaut, et seule une écriture explicite crée
 * une révision.
 */
public class InternalSettingService {

    /** 0 tant que le serveur embarqué n'écoute pas — ou toujours, dans un conteneur qui n'est pas le sien. */
    private static volatile int listeningPort;

    /** Appelé par le serveur embarqué, une fois son port ouvert. */
    public static void listeningOn(int port) {
        listeningPort = port;
    }

    /**
     * Le port réellement ouvert, pour l'affichage, ou « — » s'il n'est pas connu. Celui de la section
     * {@code server} n'est qu'une demande : un port passé en argument au lancement l'emporte.
     */
    public static String listeningPortText() {
        return listeningPort > 0 ? String.valueOf(listeningPort) : "—";
    }

    public static InternalSetting loadConfiguration() {
        return T9ConfigStore.store().active(T9ConfigStore.SERVER);
    }

    /**
     * @param mode {@link ApplyMode#RESTART} pour le prochain démarrage — le port n'est lu qu'une fois
     * @throws ConfigStoreException si le réglage est refusé
     */
    public static Revision saveConfiguration(InternalSetting setting, ApplyMode mode, String actor) {
        return T9ConfigStore.store().write(T9ConfigStore.SERVER, setting, mode, actor, "");
    }
}
