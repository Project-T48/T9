package com.projectt48.T9.functions;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Les noms d'une zone DNS, tels qu'on les saisit. */
public final class DnsName {

    private static final int MAX_LENGTH = 253;
    private static final Pattern LABEL = Pattern.compile("[a-z0-9_]([a-z0-9_-]{0,61}[a-z0-9_])?");

    private DnsName() {
    }

    /**
     * Le nom complet de ce qui est saisi : « vpn » et « vpn.exemple.test » désignent la même entrée, vide et
     * « @ » le domaine lui-même, « *.dev » tous les noms sous « dev ».
     *
     * @return vide si ce n'est pas un nom DNS ; un nom accentué se saisit sous sa forme {@code xn--}
     */
    public static Optional<String> inZone(String typed, String zone) {
        final String name = typed.strip().toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
        if (name.isEmpty() || name.equals("@") || name.equals(zone)) return Optional.of(zone);

        final String full = name.endsWith("." + zone) ? name : name + "." + zone;
        if (full.length() > MAX_LENGTH) return Optional.empty();
        final String[] labels = full.split("\\.", -1);
        for (int i = 0; i < labels.length; i++) {
            if (!(i == 0 && labels[i].equals("*")) && !LABEL.matcher(labels[i]).matches()) return Optional.empty();
        }
        return Optional.of(full);
    }
}
