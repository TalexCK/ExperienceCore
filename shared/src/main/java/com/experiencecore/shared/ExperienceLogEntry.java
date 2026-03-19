package com.experiencecore.shared;

import java.time.Instant;
import java.util.UUID;

public record ExperienceLogEntry(
        long id,
        UUID playerId,
        String playerName,
        long changeAmount,
        long balanceAfter,
        long baseExperience,
        double multiple,
        ExperienceOutcome outcome,
        String source,
        Instant createdAt
) {
}
