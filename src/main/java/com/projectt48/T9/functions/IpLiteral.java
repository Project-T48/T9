package com.projectt48.T9.functions;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Une adresse IP écrite en chiffres. Un nom de machine n'en est pas une : le chercher dépendrait du
 * réseau, et sa réponse peut changer.
 */
public final class IpLiteral {

    private static final List<Range> RESERVED_V4 = Stream.of("0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8",
            "169.254.0.0/16", "172.16.0.0/12", "192.0.0.0/24", "192.0.2.0/24", "192.88.99.0/24", "192.168.0.0/16",
            "198.18.0.0/15", "198.51.100.0/24", "203.0.113.0/24", "224.0.0.0/4", "240.0.0.0/4").map(Range::of).toList();
    private static final Range PUBLIC_V6 = Range.of("2000::/3");
    private static final List<Range> RESERVED_V6 = Stream.of("2001::/23", "2001:db8::/32", "3fff::/20").map(Range::of).toList();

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
     * Une adresse à laquelle Internet peut répondre. Ni une adresse de réseau local ou de boucle, ni celles que
     * l'IANA réserve : documentation, essais, multidiffusion, tunnels Teredo.
     */
    public static boolean isPublic(InetAddress address) {
        final byte[] bytes = address.getAddress();
        if (bytes.length == 4) return RESERVED_V4.stream().noneMatch(range -> range.contains(bytes));
        // hors de 2000::/3, l'IPv6 n'a rien de public
        return PUBLIC_V6.contains(bytes) && RESERVED_V6.stream().noneMatch(range -> range.contains(bytes));
    }

    /** Une plage d'adresses, écrite « 10.0.0.0/8 ». */
    private record Range(byte[] first, int prefix) {

        private static Range of(String text) {
            final String[] parts = text.split("/");
            return new Range(InetAddress.ofLiteral(parts[0]).getAddress(), Integer.parseInt(parts[1]));
        }

        private boolean contains(byte[] address) {
            for (int bit = 0; bit < prefix; bit++) {
                final int mask = 0x80 >> bit % 8;
                if ((address[bit / 8] & mask) != (first[bit / 8] & mask)) return false;
            }
            return true;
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
