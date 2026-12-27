package com.projectt48.T9.service;

import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.model.Register;
import com.projectt48.T9.db.RegisterDataBase;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class RegisterService {

    private static final RegisterDataBase repository = new RegisterDataBase();

    private static HashMap<String, Register> loadRegisterConfiguration(String idUser) {
        // Chargement direct depuis la DB H2
        HashMap<String, Register> config = repository.loadAllRegisters(idUser);
        return config != null ? config : new HashMap<>();
    }

    /**
     * Construit un index inversé à la volée : Map<idConf, idRegister>
     * Permet de transformer une recherche O(N * M) en une recherche O(1).
     */
    private static Map<String, String> buildInvertedIndex(HashMap<String, Register> configuration) {
        Map<String, String> invertedIndex = new HashMap<>();
        if (configuration == null) return invertedIndex;

        for (Map.Entry<String, Register> entry : configuration.entrySet()) {
            String idRegister = entry.getKey();
            Register register = entry.getValue();

            if (register != null && register.getListIdConf() != null) {
                for (String idConf : register.getListIdConf()) {
                    if (idConf != null) {
                        invertedIndex.put(idConf, idRegister);
                    }
                }
            }
        }
        return invertedIndex;
    }

    public static Register getConfigurationRegister(String idUser, @NotNull RegisterNormalised normalised) {
        if (normalised == null || idUser == null || idUser.isEmpty()) return null;
        HashMap<String, Register> configuration = loadRegisterConfiguration(idUser);
        return configuration.get(normalised.getValue().getIdRegister());
    }

    public static ArrayList<Register> getAllConfigurationRegister(String idUser) {
        if (idUser == null || idUser.isEmpty()) return new ArrayList<>();

        HashMap<String, Register> configuration = loadRegisterConfiguration(idUser);
        return new ArrayList<>(configuration.values());
    }

    /**
     * Version optimisée drastiquement : Complexité O(1) sur la recherche d'identifiant
     * grâce à la résolution par index inversé de la Map H2.
     */
    public static String getIdRegister(String idUser, String idConf) {
        if (idUser == null || idUser.isEmpty() || idConf == null || idConf.isEmpty()) {
            return null;
        }

        HashMap<String, Register> configuration = loadRegisterConfiguration(idUser);

        // Génération de l'index à plat à partir du chargement
        Map<String, String> lookupIndex = buildInvertedIndex(configuration);

        // Recherche instantanée par clé
        return lookupIndex.get(idConf);
    }
}