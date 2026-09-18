package com.projectt48.T9.interfaces;

import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.DnsUpdateResult;
import com.projectt48.T9.model.Register;
import com.projectt48.T9.db.RegisterNormalisedDataBase;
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
     * Applique les IP courantes à une entrée DNS, chez ce fournisseur.
     * <p>
     * C'est le pendant, côté opération, de ce que {@code registerNormalised.createServiceInstance()}
     * fait côté instanciation : le dispatch se fait par polymorphisme, pas par une comparaison sur
     * la constante d'énumération. Ajouter OVH ou Route53 ne demande donc plus de rouvrir
     * {@code httpRunInstantUpdate}.
     * <p>
     * La configuration n'est pas un paramètre, et c'est délibéré : l'appelant ne manipule qu'un
     * {@code ConfigurationService<?>}, dont le paramètre de type est capturé — il ne peut pas
     * construire un {@code T} à lui passer. L'implémentation va donc chercher la sienne par
     * {@link #getConfiguration(String, String)}, où elle est déjà typée.
     *
     * @param permitCreateEntry autorise la création de l'enregistrement s'il n'existe pas encore
     * @return mise à jour, inchangé, ou échec et sa raison — un refus du registrar n'est jamais une réussite. Échec aussi si ce service n'a
     *         aucune configuration enregistrée pour {@code idConf}
     */
    DnsUpdateResult updateDns(@NotNull String idUser, @NotNull String idConf, @NotNull DnsEntry item,
                     boolean permitCreateEntry, String ipV4, String ipV6) throws Exception;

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