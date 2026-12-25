/*
 *
 */
package com.projectt48.T9.configstore;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Le manifeste d'une section, {@code manifest.xml} : la liste de ses révisions.
 *
 * <p>Classe et non record, champs non finals : globalModel relit un objet par réflexion. Une liste
 * vide est écrite comme un élément vide et relue {@code null} ; les accesseurs le rattrapent.
 */
public class RevisionManifest implements Serializable {

    private String section = "";
    private int lastRev;
    private ArrayList<Revision> revisions = new ArrayList<>();

    public RevisionManifest() {
    }

    public RevisionManifest(String section, int lastRev) {
        this.section = section;
        this.lastRev = lastRev;
    }

    public String getSection() {
        return section == null ? "" : section;
    }

    public int getLastRev() {
        return lastRev;
    }

    /** Les révisions, de la plus ancienne à la plus récente. */
    public List<Revision> getRevisions() {
        if (revisions == null) revisions = new ArrayList<>();
        revisions.sort(Comparator.comparingInt(Revision::rev));
        return revisions;
    }

    int nextRev() {
        lastRev = Math.max(lastRev, getRevisions().stream().mapToInt(Revision::rev).max().orElse(0)) + 1;
        return lastRev;
    }

    void add(Revision revision) {
        getRevisions().add(revision);
    }

    Optional<Revision> find(int rev) {
        return getRevisions().stream().filter(revision -> revision.rev() == rev).findFirst();
    }

    Optional<Revision> withStatus(RevisionStatus status) {
        return getRevisions().stream().filter(revision -> revision.status() == status)
                .max(Comparator.comparingInt(Revision::rev));
    }

    void replace(Revision revision) {
        final List<Revision> list = getRevisions();
        for (int index = 0; index < list.size(); index++) {
            if (list.get(index).rev() == revision.rev()) {
                list.set(index, revision);
                return;
            }
        }
        list.add(revision);
    }

    /** Fait passer toute révision dans l'état {@code from} à l'état {@code to}. */
    void transition(RevisionStatus from, RevisionStatus to) {
        final List<Revision> list = getRevisions();
        for (int index = 0; index < list.size(); index++) {
            if (list.get(index).status() == from) list.set(index, list.get(index).withStatus(to));
        }
    }

    void remove(int rev) {
        getRevisions().removeIf(revision -> revision.rev() == rev);
    }
}
