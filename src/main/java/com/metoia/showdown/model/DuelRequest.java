package com.metoia.showdown.model;

import java.time.Instant;
import java.util.UUID;

public record DuelRequest(
        UUID id,
        UUID challengerUuid,
        UUID targetUuid,
        String arenaName,
        double wager,
        Instant createdAt
) {
}
