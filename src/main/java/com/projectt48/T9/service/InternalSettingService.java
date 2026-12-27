package com.projectt48.T9.service;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.configstore.ConfigStoreException;
import com.projectt48.T9.configstore.Revision;
import com.projectt48.T9.records.InternalSetting;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Optional;

/**
 * Le réglage interne du serveur — adresse, port, options de service — porté par la section {@code server}
 * du socle de configuration.
 *
 * <p>La lecture n'écrit pas : une section absente sert ses valeurs par défaut, et seule une écriture explicite crée
 * une révision.
 */
public class InternalSettingService {

    /** {@code null} tant que le serveur embarqué n'écoute pas — ou toujours, dans un conteneur qui n'est pas le sien. */
    private static volatile InetSocketAddress listening;

    /** Appelé par le serveur embarqué, une fois son port ouvert. */
    public static void listeningOn(InetAddress address, int port) {
        listening = new InetSocketAddress(address, port);
    }

    /**
     * Le port réellement ouvert, pour l'affichage, ou « — » s'il n'est pas connu. Celui de la section
     * {@code server} n'est qu'une demande : un port passé en argument au lancement l'emporte.
     */
    public static String listeningPortText() {
        final InetSocketAddress current = listening;
        return current == null ? "—" : String.valueOf(current.getPort());
    }

    /**
     * L'adresse sur laquelle T9 répond réellement, si elle est connue. Celle du réglage n'est qu'une demande :
     * une adresse que la machine n'a pas est remplacée au démarrage.
     */
    public static Optional<InetAddress> listeningAddress() {
        return Optional.ofNullable(listening).map(InetSocketAddress::getAddress);
    }

    public static InternalSetting loadConfiguration() {
        return T9ConfigStore.store().active(T9ConfigStore.SERVER);
    }

    /**
     * @param mode {@link ApplyMode#RESTART} pour le prochain démarrage — l'adresse et le port ne sont lus qu'une fois
     * @throws ConfigStoreException si le réglage est refusé
     */
    public static Revision saveConfiguration(InternalSetting setting, ApplyMode mode, String actor) {
        return T9ConfigStore.store().write(T9ConfigStore.SERVER, setting, mode, actor, "");
    }
}
