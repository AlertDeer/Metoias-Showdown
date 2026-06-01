package com.metoia.showdown.model;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Location;

public record Arena(
        String name,
        UUID ownerUuid,
        Location spawnOne,
        Location spawnTwo,
        Instant createdAt,
        int totalDuelsHosted
) {
    public String key() {
        return key(name);
    }

    public boolean isComplete() {
        return spawnOne != null && spawnTwo != null;
    }

    public static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
