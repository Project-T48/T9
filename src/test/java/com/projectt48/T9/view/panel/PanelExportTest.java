package com.projectt48.T9.view.panel;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que l'audit et les journaux filtrent, et le fichier qu'ils remettent. */
class PanelExportTest {

    @Test
    void aSpreadsheetReadsEveryCellAsText() {
        final String csv = new String(CsvText.of(List.of("Date", "Détails"), List.of(
                List.of("2026-12-26", "un ; deux \"trois\"\nquatre"),
                Arrays.asList("=1+1", null),
                List.of("-5", "@SUM(A1)"))), StandardCharsets.UTF_8);

        assertEquals("\uFEFFDate;Détails\r\n"
                + "2026-12-26;\"un ; deux \"\"trois\"\"\nquatre\"\r\n"
                + "'=1+1;\r\n"
                + "'-5;'@SUM(A1)\r\n", csv);
    }

    @Test
    void aPeriodCountsToday() {
        final LocalDate today = LocalDate.of(2026, 12, 26);
        assertTrue(PanelPeriod.TODAY.includes(today, today));
        assertFalse(PanelPeriod.TODAY.includes(today.minusDays(1), today));
        assertTrue(PanelPeriod.WEEK.includes(today.minusDays(6), today));
        assertFalse(PanelPeriod.WEEK.includes(today.minusDays(7), today));
        assertFalse(PanelPeriod.MONTH.includes(today.minusDays(30), today));
        assertTrue(PanelPeriod.ALL.includes(today.minusYears(3), today));
    }
}
