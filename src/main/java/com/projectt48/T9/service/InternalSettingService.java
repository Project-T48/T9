package com.projectt48.T9.service;


import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.configstore.ConfigStore;
import com.projectt48.T9.configstore.ConfigStoreException;
import com.projectt48.T9.configstore.Revision;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.functions.PathUtil;
import com.projectt48.T9.records.InternalSetting;
import com.projectt48.logFacility.LogAPI;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static com.projectt48.T9.enums.CommonDir.internalConf;
import static com.projectt48.T9.enums.CommonDir.resourceDir;
import static com.projectt48.T9.functions.SaveUtil.readObjectFromModel;

/**
 * Le réglage interne du serveur — port, options de service — porté par la section {@code server}
 * du socle de configuration.
 *
 * <p>Il était écrit en JSON sous {@code resource/T9-config.json}, et réécrit avec ses valeurs par
 * défaut à chaque lecture qui ne le trouvait pas. La lecture n'écrit plus : une section absente sert
 * ses valeurs par défaut, et seule une écriture explicite crée une révision.
 */
public class InternalSettingService {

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

    /**
     * Reprend {@code resource/T9-config.json} comme première révision de la section, puis le met de
     * côté sous {@code .json.migrated}. Rien n'est repris si la section existe déjà.
     *
     * @return vrai si le réglage a été repris
     */
    static boolean migrateLegacyFormat() {
        final ConfigStore store = T9ConfigStore.store();
        if (store.hasActive(T9ConfigStore.SERVER) || store.hasPending(T9ConfigStore.SERVER)) return false;

        final InternalSetting legacy = (InternalSetting) readObjectFromModel(resourceDir, internalConf.getValue(), InternalSetting.class);
        if (legacy == null) return false;

        final String source = "resource/" + internalConf.getValue() + ".json";
        try {
            store.activate(T9ConfigStore.SERVER, legacy, ApplyMode.HOT, ConfigStore.ACTOR_SYSTEM, "reprise de " + source);
        } catch (ConfigStoreException refused) {
            LogAPI.error(LogChannel.globalLog.getValue(), "reprise de " + source + " impossible : " + refused.getMessage());
            return false;
        }

        final Path json = Path.of(PathUtil.getPath(resourceDir, internalConf.getValue() + ".json"));
        try {
            Files.move(json, json.resolveSibling(json.getFileName() + ".migrated"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LogAPI.warn(LogChannel.globalLog.getValue(), source + " repris mais non renommé : " + e.getMessage());
        }
        return true;
    }
}
