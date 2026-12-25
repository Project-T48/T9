package com.projectt48.T9.configstore;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** What the store does to the texts it keeps. */
final class StoredText {

    private StoredText() {
    }

    static String sha256(String content) {
        if (content == null) return "";
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 missing from the JDK", impossible);
        }
    }

    /**
     * A comment or an audit detail, without the characters a file does not give back: writing refuses them, and an
     * audit entry must not be lost for a non-breaking space.
     */
    static String plain(String text) {
        if (text == null) return null;
        final StringBuilder kept = new StringBuilder(text.length());
        text.replace("\r\n", "\n").codePoints().forEach(c -> {
            if (c == '\n' || c == '\t') kept.append((char) c);
            else if (c == '\r') kept.append('\n');
            else if (c == 0xFEFF || c == 0x200B) return;
            else if (Character.isISOControl(c) || c == 0xA0 || c == 0x2007 || c == 0x202F || c == 0x205F) kept.append(' ');
            else if ((c >= 0xD800 && c <= 0xDFFF) || c == 0xFFFE || c == 0xFFFF) kept.append('?');
            else kept.appendCodePoint(c);
        });
        return kept.toString();
    }
}
