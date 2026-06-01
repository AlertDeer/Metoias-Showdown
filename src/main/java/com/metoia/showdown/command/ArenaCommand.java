package com.metoia.showdown.command;

import com.metoia.showdown.arena.ArenaRepository;
import com.metoia.showdown.message.MessageService;
import com.metoia.showdown.model.Arena;
import com.metoia.showdown.util.Scheduler;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ArenaCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of("create", "setspawn1", "setspawn2", "list", "info", "delete");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z");

    private final Plugin plugin;
    private final ArenaRepository arenaRepository;
    private final MessageService messages;

    public ArenaCommand(Plugin plugin, ArenaRepository arenaRepository, MessageService messages) {
        this.plugin = plugin;
        this.arenaRepository = arenaRepository;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (args.length == 0) {
            sender.sendMessage(messages.component("arena.usage", Map.of()));
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "create" -> create(sender, args);
            case "setspawn1" -> setSpawn(sender, args, 1);
            case "setspawn2" -> setSpawn(sender, args, 2);
            case "list" -> list(sender);
            case "info" -> info(sender, args);
            case "delete" -> delete(sender, args);
            default -> sender.sendMessage(messages.component("arena.usage", Map.of()));
        }
        return true;
    }

    private void create(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can create arenas.");
            return;
        }
        if (!player.hasPermission("metoiasshowdown.arena.create")) {
            player.sendMessage(messages.component("general.no-permission", Map.of()));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(messages.component("arena.usage", Map.of()));
            return;
        }

        String name = args[1];
        arenaRepository.create(name, player.getUniqueId()).whenComplete((created, throwable) -> Scheduler.sync(plugin, () -> {
            if (throwable != null) {
                player.sendMessage(messages.component("general.database-error", Map.of()));
                return;
            }
            arenaRepository.list();
            player.sendMessage(messages.component(created ? "arena.created" : "arena.exists", Map.of("arena", name)));
        }));
    }

    private void setSpawn(CommandSender sender, String[] args, int spawnNumber) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can set arena spawns.");
            return;
        }
        if (!player.hasPermission("metoiasshowdown.arena.edit")) {
            player.sendMessage(messages.component("general.no-permission", Map.of()));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(messages.component("arena.usage", Map.of()));
            return;
        }

        String name = args[1];
        arenaRepository.setSpawn(name, spawnNumber, player.getLocation()).whenComplete((updated, throwable) -> Scheduler.sync(plugin, () -> {
            if (throwable != null) {
                player.sendMessage(messages.component("general.database-error", Map.of()));
                return;
            }
            arenaRepository.list();
            player.sendMessage(messages.component(updated ? "arena.spawn-set" : "arena.not-found", Map.of(
                    "arena", name,
                    "spawn", Integer.toString(spawnNumber)
            )));
        }));
    }

    private void list(CommandSender sender) {
        arenaRepository.list().whenComplete((arenas, throwable) -> Scheduler.sync(plugin, () -> {
            if (throwable != null) {
                sender.sendMessage(messages.component("general.database-error", Map.of()));
                return;
            }
            if (arenas.isEmpty()) {
                sender.sendMessage(messages.component("arena.none", Map.of()));
                return;
            }
            sender.sendMessage(messages.component("arena.list-header", Map.of("count", Integer.toString(arenas.size()))));
            for (Arena arena : arenas) {
                sender.sendMessage(messages.component("arena.list-entry", Map.of(
                        "arena", arena.name(),
                        "duels", Integer.toString(arena.totalDuelsHosted()),
                        "status", arena.isComplete() ? "ready" : "incomplete"
                )));
            }
        }));
    }

    private void info(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(messages.component("arena.usage", Map.of()));
            return;
        }
        String name = args[1];
        arenaRepository.find(name).whenComplete((arenaOptional, throwable) -> Scheduler.sync(plugin, () -> {
            if (throwable != null) {
                sender.sendMessage(messages.component("general.database-error", Map.of()));
                return;
            }
            if (arenaOptional.isEmpty()) {
                sender.sendMessage(messages.component("arena.not-found", Map.of("arena", name)));
                return;
            }
            Arena arena = arenaOptional.get();
            sender.sendMessage(messages.component("arena.info", Map.of(
                    "arena", arena.name(),
                    "owner", arena.ownerUuid().toString(),
                    "created", DATE_FORMAT.format(arena.createdAt().atZone(ZoneId.systemDefault())),
                    "duels", Integer.toString(arena.totalDuelsHosted()),
                    "status", arena.isComplete() ? "ready" : "incomplete"
            )));
        }));
    }

    private void delete(CommandSender sender, String[] args) {
        if (!sender.hasPermission("metoiasshowdown.arena.delete")) {
            sender.sendMessage(messages.component("general.no-permission", Map.of()));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(messages.component("arena.usage", Map.of()));
            return;
        }

        String name = args[1];
        arenaRepository.delete(name).whenComplete((deleted, throwable) -> Scheduler.sync(plugin, () -> {
            if (throwable != null) {
                sender.sendMessage(messages.component("general.database-error", Map.of()));
                return;
            }
            arenaRepository.list();
            sender.sendMessage(messages.component(deleted ? "arena.deleted" : "arena.not-found", Map.of("arena", name)));
        }));
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (args.length == 1) {
            return SUBCOMMANDS.stream().filter(value -> value.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2 && List.of("setspawn1", "setspawn2", "info", "delete").contains(args[0].toLowerCase())) {
            List<String> names = new ArrayList<>(arenaRepository.cachedArenas().stream()
                    .map(Arena::name)
                    .filter(value -> value.toLowerCase().startsWith(args[1].toLowerCase()))
                    .toList());
            return names;
        }
        return List.of();
    }
}
