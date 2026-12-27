package com.projectt48.T9.interfaces;

import com.projectt48.T9.model.Register;
import com.projectt48.T9.db.RegisterNormalisedDataBase;
import com.projectt48.T9.service.PublicAddresses;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;

import static com.projectt48.T9.service.RegisterService.getAllConfigurationRegister;

public interface ConfigurationService<T> {

    // Instance unique partagée pour les opérations SQL
    RegisterNormalisedDataBase SQL_MANAGER = new RegisterNormalisedDataBase();

    Class<T> getModelClass();

    String getTargetRegisterId();

    String getUniqueKey(T conf);

    /**
     * Ouvre une zone chez ce fournisseur, le temps d'en mettre les entrées à jour. Rien n'est demandé au
     * registrar avant la première entrée, ni aucune adresse avant qu'une entrée en ait besoin.
     * <p>
     * C'est le pendant, côté opération, de ce que {@code registerNormalised.createServiceInstance()} fait
     * côté instanciation : le dispatch se fait par polymorphisme, pas par une comparaison sur la constante
     * d'énumération. Ajouter OVH ou Route53 ne demande donc pas de rouvrir le moteur.
     * <p>
     * La configuration n'est pas un paramètre, et c'est délibéré : l'appelant ne manipule qu'un
     * {@code ConfigurationService<?>}, dont le paramètre de type est capturé — il ne peut pas
     * construire un {@code T} à lui passer. L'implémentation va donc chercher la sienne par
     * {@link #getConfiguration(String, String)}, où elle est déjà typée.
     *
     * @param permitCreateEntry autorise la création d'un enregistrement qui n'existe pas encore
     * @return une zone dont chaque entrée échoue, avec la raison, si ce service n'a aucune configuration
     *         enregistrée pour {@code idConf}
     */
    OpenZone openZone(@NotNull String idUser, @NotNull String idConf, boolean permitCreateEntry, @NotNull PublicAddresses addresses);

    default String findExistingConfigId(String idUser, T newConf) {
        ArrayList<Register> allRegisters = getAllConfigurationRegister(idUser);

        String newKey = getUniqueKey(newConf);
        if (newKey == null || newKey.isEmpty()) return null;

        for (Register register : allRegisters) {
            if (register.getIdRegister().equals(getTargetRegisterId())) {
                for (String idConf : register.getListIdConf()) {
                    T existingConf = getConfiguration(idUser, idConf);
                    if (existingConf != null && newKey.equalsIgnoreCase(getUniqueKey(existingConf))) {
                        return idConf;
                    }
                }
                break;
            }
        }
        return null;
    }

    /**
     * Sauvegarde via le gestionnaire SQL générique.
     */
    default void setConfiguration(String idUser, @NotNull String idConf, @NotNull T conf) throws Exception {
        try {
            SQL_MANAGER.saveProviderConfig(idUser, idConf, getTargetRegisterId(), conf);
        } catch (Exception e) {
            throw new Exception("Erreur lors de la sauvegarde de la configuration ID: " + idConf, e);
        }
    }

    /**
     * Récupération et désérialisation via le gestionnaire SQL générique.
     */
    default T getConfiguration(@NotNull String idUser, @NotNull String idConf) {
        return SQL_MANAGER.getProviderConfig(idUser, idConf, getModelClass());
    }

    /**
     * Récupère toutes les configurations associées à ce service.
     */
    default ArrayList<T> getAllConfigurations(String idUser) {
        if (idUser == null || idUser.isEmpty()) return new ArrayList<>();

        ArrayList<Register> allRegisters = getAllConfigurationRegister(idUser);
        if (allRegisters == null) return null;

        ArrayList<T> confs = new ArrayList<>();
        for (Register register : allRegisters) {
            if (register.getIdRegister().equals(getTargetRegisterId())) {
                for (String idConf : register.getListIdConf()) {
                    T conf = getConfiguration(idUser, idConf);
                    if (conf != null) confs.add(conf);
                }
                break;
            }
        }
        return confs;
    }
}