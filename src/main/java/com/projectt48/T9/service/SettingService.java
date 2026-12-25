package com.projectt48.T9.service;

import java.util.function.Consumer;

import com.projectt48.T9.enums.UpdateFrequency;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.ProviderIpV4;
import com.projectt48.T9.enums.ProviderIpV6;
import com.projectt48.T9.model.Setting;
import com.projectt48.T9.db.SettingDataBase;
import jakarta.validation.constraints.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class SettingService {

    private static final Map<String, SettingDataBase> repositoryCache = new ConcurrentHashMap<>();

    private static SettingDataBase getRepository(String idUser) {
        return repositoryCache.computeIfAbsent(idUser, SettingDataBase::new);
    }

    private static Setting loadDnsConfiguration(String idUser) {
        if (idUser == null || idUser.isEmpty()) return null;
        SettingDataBase repository = getRepository(idUser);
        Map<String, String> dbData = repository.loadAllVariables();
        Setting config = new Setting();

        // Aucun réglage enregistré : les valeurs par défaut, sans rien écrire. La lecture écrivait les
        // valeurs par défaut en base — ouvrir les réglages d'un compte suffisait à lui en créer
        if (dbData.isEmpty()) {
            return config;
        }

        // Mapping et conversion sécurisée (Fallback vers les valeurs par défaut du POJO si absent)
        config.setPermitCreateEntry(getBool(dbData, "permitCreateEntry", config.isPermitCreateEntry()));
        config.setFirstRunRunning(getBool(dbData, "firstRunRunning", config.isFirstRunRunning()));


        // Enums mapping : une valeur inconnue — constante renommée ou retirée — garde la valeur par
        // défaut. Elle levait, et l'exception, remontée jusqu'au cycle du moteur, le bloquait
        config.setIpTypeVerify(getEnum(dbData, "ipTypeVerify", IpSupport.class, config.getIpTypeVerify()));
        config.setUpdateFrequency(getEnum(dbData, "updateFrequency", UpdateFrequency.class, config.getUpdateFrequency()));
        config.setIpV4(getEnum(dbData, "ipV4", ProviderIpV4.class, config.getIpV4()));
        config.setIpV6(getEnum(dbData, "ipV6", ProviderIpV6.class, config.getIpV6()));

        return config;
    }

    /** Des réglages ont-ils déjà été enregistrés pour ce compte — par lui ou par un administrateur ? */
    public static boolean hasStoredSettings(String idUser) {
        if (idUser == null || idUser.isEmpty()) return false;
        return !getRepository(idUser).loadAllVariables().isEmpty();
    }

    public static Setting getConfigurationSetting(@Nullable String idUser) {
        Setting config = loadDnsConfiguration(idUser);
        if (config == null) config = new Setting();
        return config;
    }

    /**
     * Relit les réglages de l'utilisateur, applique un changement, réécrit : l'unique chemin
     * d'écriture d'un réglage depuis l'interface.
     */
    public static Setting updateSetting(String idUser, @NotNull Consumer<Setting> change) {
        final Setting setting = getConfigurationSetting(idUser);
        change.accept(setting);
        setConfigurationSetting(idUser, setting);
        return setting;
    }

    public static void setConfigurationSetting(String idUser, @NotNull Setting conf) {
        if (conf == null) return;
        if (idUser == null || idUser.isEmpty()) return;

        SettingDataBase repository = getRepository(idUser);
        // On éclate l'objet ligne par ligne dans la DB
        repository.saveVariable("permitCreateEntry", String.valueOf(conf.isPermitCreateEntry()));
        repository.saveVariable("firstRunRunning", String.valueOf(conf.isFirstRunRunning()));

        repository.saveVariable("ipTypeVerify", conf.getIpTypeVerify().name());
        repository.saveVariable("updateFrequency", conf.getUpdateFrequency().name());
        repository.saveVariable("ipV4", conf.getIpV4().name());
        repository.saveVariable("ipV6", conf.getIpV6().name());
    }

    private static <E extends Enum<E>> E getEnum(Map<String, String> data, String key, Class<E> type, E defaultValue) {
        final String value = data.get(key);
        if (value == null) return defaultValue;
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException unknown) {
            return defaultValue;
        }
    }

    // Helper pour simplifier l'extraction des booleens
    private static boolean getBool(Map<String, String> data, String key, boolean defaultValue) {
        if (data.containsKey(key)) {
            return Boolean.parseBoolean(data.get(key));
        }
        return defaultValue;
    }
}