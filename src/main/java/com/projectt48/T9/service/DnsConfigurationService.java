package com.projectt48.T9.service;

import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.model.Register;
import com.projectt48.T9.db.DnsListDataBase;
import com.projectt48.T9.records.DnsSummary;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.projectt48.T9.service.RegisterService.getAllConfigurationRegister;

public class DnsConfigurationService {

    private static final DnsListDataBase repository = new DnsListDataBase();

    protected static DnsList loadDnsConfiguration(String idUser, String idDomain) {
        if (idUser == null || idUser.isEmpty() || idDomain == null || idDomain.isEmpty()) return null;

        return repository.getDnsListByDomain(idUser, idDomain);
    }

    public static List<String> getAllIdConf(String idUser) {
        if (idUser == null || idUser.isEmpty()) return new ArrayList<>();

        List<String> confIds = new ArrayList<>();
        Map<RegisterNormalised, List<String>> map = new HashMap<>();
        for (Register register : getAllConfigurationRegister(idUser)) {
            RegisterNormalised enumRegister = RegisterNormalised.fromIdRegister(register.getIdRegister());
            map.computeIfAbsent(enumRegister, k -> new ArrayList<>()).addAll(register.getListIdConf());
        }
        map.values().forEach(confIds::addAll);
        return confIds;
    }

    public static void addConfigurationDNS(@NotNull String idUser, @NotNull String idDomain, @NotNull DnsEntry dns) {
        if (idDomain == null || dns == null || idUser == null || idUser.isEmpty()) return;

        // SQL MERGE gère l'ajout ou le remplacement nativement
        repository.saveDns(idUser, idDomain, dns);
    }

    /** L'état d'une entrée après son passage dans le moteur ; sans effet si elle a été retirée entre-temps. */
    static void saveState(String idUser, String idDomain, DnsEntry dns) {
        repository.saveState(idUser, idDomain, dns);
    }

    public static DnsEntry getConfigurationDNS(@NotNull String idUser, @NotNull String idDomain, @NotNull String idSubDomain) {
        if (idDomain == null || idSubDomain == null || idUser == null || idUser.isEmpty()) return null;

        DnsList container = loadDnsConfiguration(idUser, idDomain);
        if (container == null) return null;

        for (DnsEntry dns : container.getDnsList()) {
            if (dns.idSubDomain.equals(idSubDomain)) {
                return dns;
            }
        }
        return null;
    }

    public static DnsList getAllConfigurationDNS(@NotNull String idUser, @NotNull String idDomain) {
        return loadDnsConfiguration(idUser, idDomain);
    }

    /** L'état de toutes les entrées, tous comptes confondus. */
    public static DnsSummary summary() {
        return repository.summary(null);
    }

    /** L'état des entrées d'un seul compte. */
    public static DnsSummary summary(@NotNull String idUser) {
        return repository.summary(Objects.requireNonNull(idUser));
    }

    public static void removeConfigurationDNS(@NotNull String idUser, @NotNull String idDomain, @NotNull String idSubDomain) {
        if (idDomain == null || idSubDomain == null || idUser == null || idUser.isEmpty()) return;

        // Suppression ciblée en BDD
        repository.deleteDns(idUser, idDomain, idSubDomain);
    }
}