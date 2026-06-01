package com.metoia.showdown.command;

import com.metoia.showdown.duel.DuelManager;
import com.metoia.showdown.gui.MenuManager;
import com.metoia.showdown.message.MessageService;
import java.util.Map;
import java.util.UUID;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class DuelCommand implements CommandExecutor {
    private final MenuManager menuManager;
    private final DuelManager duelManager;
    private final MessageService messages;

    public DuelCommand(MenuManager menuManager, DuelManager duelManager, MessageService messages) {
        this.menuManager = menuManager;
        this.duelManager = duelManager;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }

        if (args.length >= 2 && args[0].equalsIgnoreCase("accept")) {
            handleAccept(player, args[1]);
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("decline")) {
            handleDecline(player, args[1]);
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("forfeit")) {
            duelManager.forfeit(player);
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("status")) {
            player.sendMessage(duelManager.debugState(player));
            return true;
        }

        if (!player.hasPermission("metoiasshowdown.duel")) {
            player.sendMessage(messages.component("general.no-permission", Map.of()));
            return true;
        }

        menuManager.openTargets(player, 0);
        return true;
    }

    private void handleAccept(Player player, String rawId) {
        try {
            duelManager.accept(player, UUID.fromString(rawId));
        } catch (IllegalArgumentException exception) {
            player.sendMessage(messages.component("duel.request-missing", Map.of()));
        }
    }

    private void handleDecline(Player player, String rawId) {
        try {
            duelManager.decline(player, UUID.fromString(rawId));
        } catch (IllegalArgumentException exception) {
            player.sendMessage(messages.component("duel.request-missing", Map.of()));
        }
    }
}
