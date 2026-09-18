/*
 *
 */
package com.projectt48.T9.configstore;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Un fichier du journal d'audit : les entrées d'une journée, {@code audit/yyyy-MM-dd.xml}.
 */
public class AuditDay implements Serializable {

    private String day = "";
    private ArrayList<AuditEntry> entries = new ArrayList<>();

    public AuditDay() {
    }

    public AuditDay(String day) {
        this.day = day;
    }

    public String getDay() {
        return day == null ? "" : day;
    }

    public List<AuditEntry> getEntries() {
        if (entries == null) entries = new ArrayList<>();
        return entries;
    }

    void add(AuditEntry entry) {
        getEntries().add(entry);
    }
}
