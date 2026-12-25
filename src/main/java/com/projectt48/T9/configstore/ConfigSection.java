/*
 *
 */
package com.projectt48.T9.configstore;

import java.io.Serializable;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * La déclaration d'une section de configuration : un répertoire {@code config/<id>/}, un type
 * sérialisé en XML par globalModel, un mode d'application par défaut.
 *
 * <p>Le type devrait être immuable — un record de préférence : la valeur active est gardée en
 * mémoire et rendue telle quelle à chaque lecture, si bien qu'un objet modifié en place changerait
 * la configuration en service sans révision.
 *
 * @param id        nom du répertoire ; lettres, chiffres, {@code -} et {@code _}
 * @param type      classe relue depuis le XML
 * @param mode      mode d'application par défaut
 * @param defaults  la valeur d'une installation neuve
 * @param validator rend un message d'erreur, ou {@code null} si la valeur est acceptable
 */
public record ConfigSection<T extends Serializable>(String id,
                                                    Class<T> type,
                                                    ApplyMode mode,
                                                    Supplier<T> defaults,
                                                    Function<T, String> validator) {

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    public ConfigSection {
        Objects.requireNonNull(id, "id");
        if (!ID.matcher(id).matches()) throw new IllegalArgumentException("identifiant de section invalide : " + id);
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(defaults, "defaults");
        if (validator == null) validator = value -> null;
    }

    public static <T extends Serializable> ConfigSection<T> of(String id, Class<T> type, ApplyMode mode,
                                                               Supplier<T> defaults) {
        return new ConfigSection<>(id, type, mode, defaults, null);
    }

    /** L'erreur de validation, ou {@code null}. Une valeur {@code null} n'est jamais acceptable. */
    public String validate(T value) {
        if (value == null) return "valeur absente";
        try {
            return validator.apply(value);
        } catch (RuntimeException e) {
            return "validation impossible : " + e.getMessage();
        }
    }
}
