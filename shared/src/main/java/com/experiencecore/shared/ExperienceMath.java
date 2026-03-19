package com.experiencecore.shared;

public final class ExperienceMath {

    private ExperienceMath() {
    }

    public static long calculateGameDelta(long baseExperience, double multiple, int totalPlayers, int winnerCount) {
        if (baseExperience <= 0) {
            throw new IllegalArgumentException("baseExperience 必须大于 0");
        }
        if (multiple <= 0) {
            throw new IllegalArgumentException("multiple 必须大于 0");
        }
        if (totalPlayers <= 0) {
            throw new IllegalArgumentException("totalPlayers 必须大于 0");
        }
        if (winnerCount <= 0) {
            throw new IllegalArgumentException("winnerCount 必须大于 0");
        }

        double raw = (double) baseExperience * totalPlayers * multiple / winnerCount;
        return Math.max(1L, Math.round(raw));
    }
}
