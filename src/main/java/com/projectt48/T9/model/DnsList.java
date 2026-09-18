package com.projectt48.T9.model;

import org.jetbrains.annotations.NotNull;

import java.io.Serializable;
import java.util.ArrayList;

public class DnsList implements Serializable {

    public @NotNull String nameDomain = "";
    // Si la clé String représentait l'idSubDomain ou une catégorie,
    // tu peux l'adapter, ici on stocke la liste
    private ArrayList<DnsEntry> dnsList = new ArrayList<>();

    public @NotNull String getNameDomain() {
        return nameDomain;
    }

    public void setNameDomain(@NotNull String nameDomain) {
        this.nameDomain = nameDomain;
    }

    public ArrayList<DnsEntry> getDnsList() {
        if (dnsList == null) {
            dnsList = new ArrayList<>();
        }
        return dnsList;
    }

    public void setDnsList(ArrayList<DnsEntry> dnsList) {
        this.dnsList = dnsList;
    }

    public void addDNS(DnsEntry dns) {
        if (this.dnsList == null) this.dnsList = new ArrayList<>();
        if (dns != null) {
            if (this.dnsList.contains(dns)) return;
            else this.dnsList.add(dns);
        }
    }
}
