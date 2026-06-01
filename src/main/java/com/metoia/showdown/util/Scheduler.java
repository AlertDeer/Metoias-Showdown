package com.metoia.showdown.util;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

public final class Scheduler {
    private Scheduler() {
    }

    public static void sync(Plugin plugin, Runnable runnable) {
        Bukkit.getScheduler().runTask(plugin, runnable);
    }

    public static <T> Consumer<T> syncConsumer(Plugin plugin, Consumer<T> consumer) {
        return value -> sync(plugin, () -> consumer.accept(value));
    }

    public static <T> void syncResult(Plugin plugin, CompletableFuture<T> future, Consumer<T> success, Consumer<Throwable> failure) {
        future.whenComplete((value, throwable) -> sync(plugin, () -> {
            if (throwable != null) {
                failure.accept(throwable);
            } else {
                success.accept(value);
            }
        }));
    }
}
