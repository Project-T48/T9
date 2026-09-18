/*
 *
 */
package com.projectt48.T9.configstore;

/**
 * Ce qu'a donné la promotion d'une section.
 *
 * @param rev   la révision promue ou refusée ; 0 si rien n'attendait
 * @param error la raison du refus ; vide sinon
 */
public record PromotionResult(String section, Outcome outcome, int rev, String error) {

    public enum Outcome {
        NONE, PROMOTED, FAILED
    }

    public PromotionResult {
        if (error == null) error = "";
    }

    static PromotionResult none(String section) {
        return new PromotionResult(section, Outcome.NONE, 0, "");
    }

    static PromotionResult promoted(String section, int rev) {
        return new PromotionResult(section, Outcome.PROMOTED, rev, "");
    }

    static PromotionResult failed(String section, int rev, String error) {
        return new PromotionResult(section, Outcome.FAILED, rev, error);
    }
}
