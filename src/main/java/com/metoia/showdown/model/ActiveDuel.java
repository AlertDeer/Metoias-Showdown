package com.metoia.showdown.model;

import java.time.Instant;
import java.util.UUID;

public record ActiveDuel(
        UUID firstPlayerUuid,
        UUID secondPlayerUuid,
        String arenaName,
        double wager,
        Instant startedAt
) {
    public boolean contains(UUID playerUuid) {
        return firstPlayerUuid.equals(playerUuid) || secondPlayerUuid.equals(playerUuid);
    }

    public UUID opponentOf(UUID playerUuid) {
        if (firstPlayerUuid.equals(playerUuid)) {
            return secondPlayerUuid;
        }
        if (secondPlayerUuid.equals(playerUuid)) {
            return firstPlayerUuid;
        }
        return null;
    }
}
