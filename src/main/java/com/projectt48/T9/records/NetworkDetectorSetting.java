package com.projectt48.T9.records;

import java.io.Serializable;

/**
 * Le détecteur de changement de réseau local, section {@code networkDetector}, appliqué à chaud : un
 * détecteur en marche redémarre avec les nouvelles valeurs.
 *
 * @param pollSeconds          intervalle entre deux relevés des interfaces
 * @param stabilizationSeconds anti-rebond avant de déclencher une mise à jour
 * @param runAtStartup         le détecteur démarre avec T9 ; absent d'une section enregistrée avant ce
 *                             réglage, il vaut vrai
 */
public record NetworkDetectorSetting(int pollSeconds, int stabilizationSeconds, Boolean runAtStartup) implements Serializable {

    public NetworkDetectorSetting {
        if (runAtStartup == null) runAtStartup = true;
    }

    public static NetworkDetectorSetting defaults() {
        return new NetworkDetectorSetting(10, 15, true);
    }
}
