package com.metoia.showdown.database;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.bukkit.plugin.java.JavaPlugin;

public final class Database {
    private final JavaPlugin plugin;
    private final ExecutorService executor;
    private final String jdbcUrl;

    public Database(JavaPlugin plugin) {
        this.plugin = plugin;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "metoias-showdown-sqlite");
            thread.setDaemon(true);
            return thread;
        });
        File databaseFile = new File(plugin.getDataFolder(), "showdown.db");
        this.jdbcUrl = "jdbc:sqlite:" + databaseFile.getAbsolutePath();
    }

    public void initialize() {
        plugin.getDataFolder().mkdirs();
        execute(connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
                for (String sql : loadSchema().split(";")) {
                    String trimmed = sql.trim();
                    if (!trimmed.isEmpty()) {
                        statement.execute(trimmed);
                    }
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not initialize SQLite schema", exception);
            }
            return null;
        }).join();
    }

    public <T> CompletableFuture<T> execute(Function<Connection, T> action) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
                return action.apply(connection);
            } catch (SQLException exception) {
                throw new IllegalStateException("SQLite operation failed", exception);
            }
        }, executor);
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    private String loadSchema() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(plugin.getResource("schema.sql"), "schema.sql resource is missing"),
                StandardCharsets.UTF_8
        ))) {
            return reader.lines().collect(Collectors.joining("\n"));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not load schema.sql", exception);
        }
    }
}
