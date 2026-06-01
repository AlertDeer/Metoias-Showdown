package com.metoia.showdown.arena;

import com.metoia.showdown.database.Database;
import com.metoia.showdown.model.Arena;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

public final class ArenaRepository {
    private final Plugin plugin;
    private final Database database;
    private final List<Arena> cache = new CopyOnWriteArrayList<>();

    public ArenaRepository(Plugin plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    public CompletableFuture<Boolean> create(String name, UUID ownerUuid) {
        return database.execute(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT OR IGNORE INTO arenas (name_key, name, owner_uuid, created_at, total_duels_hosted) VALUES (?, ?, ?, ?, 0)"
            )) {
                statement.setString(1, Arena.key(name));
                statement.setString(2, name);
                statement.setString(3, ownerUuid.toString());
                statement.setTimestamp(4, Timestamp.from(Instant.now()));
                return statement.executeUpdate() > 0;
            } catch (Exception exception) {
                throw new IllegalStateException("Could not create arena", exception);
            }
        });
    }

    public CompletableFuture<Boolean> setSpawn(String name, int spawnNumber, Location location) {
        String prefix = spawnNumber == 1 ? "spawn1" : "spawn2";
        return database.execute(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE arenas
                    SET %s_world = ?, %s_x = ?, %s_y = ?, %s_z = ?, %s_yaw = ?, %s_pitch = ?
                    WHERE name_key = ?
                    """.formatted(prefix, prefix, prefix, prefix, prefix, prefix))) {
                statement.setString(1, location.getWorld().getName());
                statement.setDouble(2, location.getX());
                statement.setDouble(3, location.getY());
                statement.setDouble(4, location.getZ());
                statement.setFloat(5, location.getYaw());
                statement.setFloat(6, location.getPitch());
                statement.setString(7, Arena.key(name));
                return statement.executeUpdate() > 0;
            } catch (Exception exception) {
                throw new IllegalStateException("Could not set arena spawn", exception);
            }
        });
    }

    public CompletableFuture<List<Arena>> list() {
        return database.execute(connection -> {
            List<Arena> arenas = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM arenas ORDER BY name COLLATE NOCASE");
                    ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    arenas.add(readArena(resultSet));
                }
                cache.clear();
                cache.addAll(arenas);
                return arenas;
            } catch (Exception exception) {
                throw new IllegalStateException("Could not list arenas", exception);
            }
        });
    }

    public CompletableFuture<Optional<Arena>> find(String name) {
        return database.execute(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM arenas WHERE name_key = ?")) {
                statement.setString(1, Arena.key(name));
                try (ResultSet resultSet = statement.executeQuery()) {
                    if (!resultSet.next()) {
                        return Optional.empty();
                    }
                    return Optional.of(readArena(resultSet));
                }
            } catch (Exception exception) {
                throw new IllegalStateException("Could not find arena", exception);
            }
        });
    }

    public CompletableFuture<Boolean> delete(String name) {
        return database.execute(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("DELETE FROM arenas WHERE name_key = ?")) {
                statement.setString(1, Arena.key(name));
                return statement.executeUpdate() > 0;
            } catch (Exception exception) {
                throw new IllegalStateException("Could not delete arena", exception);
            }
        });
    }

    public List<Arena> cachedArenas() {
        return List.copyOf(cache);
    }

    public CompletableFuture<Void> incrementDuelsHosted(String name) {
        return database.execute(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE arenas SET total_duels_hosted = total_duels_hosted + 1 WHERE name_key = ?"
            )) {
                statement.setString(1, Arena.key(name));
                statement.executeUpdate();
                return null;
            } catch (Exception exception) {
                throw new IllegalStateException("Could not update arena duel count", exception);
            }
        });
    }

    private Arena readArena(ResultSet resultSet) throws Exception {
        return new Arena(
                resultSet.getString("name"),
                UUID.fromString(resultSet.getString("owner_uuid")),
                readLocation(resultSet, "spawn1"),
                readLocation(resultSet, "spawn2"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getInt("total_duels_hosted")
        );
    }

    private Location readLocation(ResultSet resultSet, String prefix) throws Exception {
        String worldName = resultSet.getString(prefix + "_world");
        if (worldName == null) {
            return null;
        }

        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            plugin.getLogger().warning("Arena references unloaded world: " + worldName);
            return null;
        }

        return new Location(
                world,
                resultSet.getDouble(prefix + "_x"),
                resultSet.getDouble(prefix + "_y"),
                resultSet.getDouble(prefix + "_z"),
                resultSet.getFloat(prefix + "_yaw"),
                resultSet.getFloat(prefix + "_pitch")
        );
    }
}
