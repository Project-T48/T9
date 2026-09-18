package com.projectt48.T9.records;

public record Countdown(
        java.util.Map<String, Long> remainingSeconds,
        java.util.Map<String, Long> totalSeconds,
        boolean isFrozen
) {
}