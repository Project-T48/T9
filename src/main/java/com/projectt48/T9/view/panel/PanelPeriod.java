/*
 *
 */
package com.projectt48.T9.view.panel;

import java.time.LocalDate;

/** Jusqu'où remontent l'audit et les journaux affichés. */
public enum PanelPeriod {
    TODAY(0), WEEK(6), MONTH(29), ALL(-1);

    private final int daysBefore;

    PanelPeriod(int daysBefore) {
        this.daysBefore = daysBefore;
    }

    /** Ce jour est-il dans la période, comptée jusqu'à {@code today} compris ? */
    public boolean includes(LocalDate day, LocalDate today) {
        return daysBefore < 0 || !day.isBefore(today.minusDays(daysBefore));
    }
}
