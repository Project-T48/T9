/*
 *
 */
package com.projectt48.T9.configstore;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Un instantané de la configuration active de toutes les sections, en un seul fichier XML.
 *
 * <p>Chaque section y est gardée sous la forme de son propre XML, en texte : l'instantané n'a pas à
 * connaître les types, et un instantané relu par une version qui a ajouté une section reste lisible.
 */
public class Snapshot implements Serializable {

    private String application = "";
    private long createdAt;
    private String actor = "";
    private ArrayList<SnapshotSection> sections = new ArrayList<>();

    public Snapshot() {
    }

    public Snapshot(String application, long createdAt, String actor) {
        this.application = application;
        this.createdAt = createdAt;
        this.actor = actor;
    }

    public String getApplication() {
        return application == null ? "" : application;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public String getActor() {
        return actor == null ? "" : actor;
    }

    public List<SnapshotSection> getSections() {
        if (sections == null) sections = new ArrayList<>();
        return sections;
    }

    void add(SnapshotSection section) {
        getSections().add(section);
    }

    /**
     * @param id  identifiant de la section
     * @param rev révision active au moment de l'instantané ; 0 si inconnue
     * @param xml le XML de la valeur active
     */
    public record SnapshotSection(String id, int rev, String xml) implements Serializable {
        public SnapshotSection {
            if (id == null) id = "";
            if (xml == null) xml = "";
        }
    }
}
