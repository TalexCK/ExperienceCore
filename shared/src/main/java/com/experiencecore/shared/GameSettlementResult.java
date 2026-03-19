package com.experiencecore.shared;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record GameSettlementResult(
        long deltaPerPlayer,
        int totalPlayers,
        int winnerCount,
        List<UUID> winners,
        List<UUID> losers,
        Map<UUID, Long> finalBalances
) {
}
