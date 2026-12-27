package com.projectt48.T9.functions;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Une adresse IP écrite en chiffres. Un nom de machine n'en est pas une : le chercher dépendrait du
 * réseau, et sa réponse peut changer.
 */
public final class IpLiteral {

    private IpLiteral() {
    }

    public static Optional<InetAddress> of(String text) {
        final String address = text == null ? "" : text.strip();
        // Java accepte aussi « 5080 » ou « 10.1 », qui désignent autre chose que ce qu'on croit lire
        if (!address.contains(":") && !address.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return Optional.empty();
        try {
            return Optional.of(InetAddress.ofLiteral(address));
        } catch (IllegalArgumentException notAnAddress) {
            return Optional.empty();
        }
    }

    /**
     * Plusieurs adresses, séparées par des virgules, des points-virgules ou des espaces.
     *
     * @throws IllegalArgumentException à la première qui n'en est pas une, avec son texte
     */
    public static List<InetAddress> list(String text) {
        final List<InetAddress> addresses = new ArrayList<>();
        for (String part : (text == null ? "" : text).split("[,;\\s]+")) {
            if (part.isBlank()) continue;
            addresses.add(of(part).orElseThrow(() -> new IllegalArgumentException("adresse IP invalide : " + part)));
        }
        return List.copyOf(addresses);
    }
}
