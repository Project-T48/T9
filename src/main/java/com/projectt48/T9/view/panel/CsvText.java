/*
 *
 */
package com.projectt48.T9.view.panel;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Un tableau en CSV, prêt pour un tableur : UTF-8 annoncé, point-virgule, une ligne par entrée.
 *
 * <p>Une cellule qui commence comme une formule est précédée d'une apostrophe : un texte venu d'ailleurs — un
 * nom de compte, une réponse de registrar — ne doit rien exécuter à l'ouverture.
 */
final class CsvText {

    static final String MEDIA_TYPE = "text/csv; charset=utf-8";

    private static final String BOM = "\uFEFF";
    private static final String FORMULA_START = "=+-@\t\r";

    private CsvText() {
    }

    static byte[] of(List<String> header, List<List<String>> rows) {
        final StringBuilder text = new StringBuilder(BOM).append(line(header));
        rows.forEach(row -> text.append(line(row)));
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String line(List<String> cells) {
        return cells.stream().map(CsvText::cell).collect(Collectors.joining(";", "", "\r\n"));
    }

    private static String cell(String value) {
        if (value == null || value.isEmpty()) return "";
        final String safe = FORMULA_START.indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return safe.matches("(?s).*[;\"\r\n].*") ? '"' + safe.replace("\"", "\"\"") + '"' : safe;
    }
}
