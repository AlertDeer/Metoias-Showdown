package com.metoia.showdown.duel;

import com.metoia.showdown.arena.ArenaRepository;
import com.metoia.showdown.economy.EconomyService;
import com.metoia.showdown.message.MessageService;
import com.metoia.showdown.model.ActiveDuel;
import com.metoia.showdown.model.Arena;
import com.metoia.showdown.model.DuelRequest;
import com.metoia.showdown.util.Scheduler;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class DuelManager {
    private final JavaPlugin plugin;
    private final ArenaRepository arenaRepository;
    private final EconomyService economy;
    private final MessageService messages;
    private final Map<UUID, DuelRequest> pendingRequests = new HashMap<>();
    private final Map<UUID, ActiveDuel> activeDuelsByPlayer = new HashMap<>();

    public DuelManager(JavaPlugin plugin, ArenaRepository arenaRepository, EconomyService economy, MessageService messages) {
        this.plugin = plugin;
        this.arenaRepository = arenaRepository;
        this.economy = economy;
        this.messages = messages;
        Bukkit.getScheduler().runTaskTimer(plugin, this::expireOldRequests, 20L * 30L, 20L * 30L);
    }

    public void sendRequest(Player challenger, Player target, Arena arena, double wager) {
        if (challenger.getUniqueId().equals(target.getUniqueId())) {
            challenger.sendMessage(messages.component("duel.self", Map.of()));
            return;
        }
        if (isInDuel(challenger.getUniqueId()) || isInDuel(target.getUniqueId())) {
            challenger.sendMessage(messages.component("duel.busy", Map.of()));
            return;
        }
        if (!arena.isComplete()) {
            challenger.sendMessage(messages.component("arena.incomplete", Map.of("arena", arena.name())));
            return;
        }
        if (wager > 0 && !economy.has(challenger, wager)) {
            challenger.sendMessage(messages.component("duel.no-money-self", Map.of("amount", economy.format(wager))));
            return;
        }

        DuelRequest request = new DuelRequest(UUID.randomUUID(), challenger.getUniqueId(), target.getUniqueId(), arena.name(), wager, Instant.now());
        pendingRequests.put(request.id(), request);

        challenger.sendMessage(messages.component("duel.sent", Map.of(
                "player", target.getName(),
                "arena", arena.name(),
                "amount", formatWager(wager)
        )));

        Component accept = Component.text("[Accept]", NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand("/duel accept " + request.id()))
                .hoverEvent(HoverEvent.showText(Component.text("Accept this duel")));
        Component decline = Component.text("[Decline]", NamedTextColor.RED)
                .clickEvent(ClickEvent.runCommand("/duel decline " + request.id()))
                .hoverEvent(HoverEvent.showText(Component.text("Decline this duel")));
        target.sendMessage(messages.component("duel.request", Map.of(
                        "player", challenger.getName(),
                        "arena", arena.name(),
                        "amount", formatWager(wager)
                ))
                .append(Component.space())
                .append(accept)
                .append(Component.space())
                .append(decline));
    }

    public void accept(Player target, UUID requestId) {
        DuelRequest request = pendingRequests.remove(requestId);
        if (request == null || !request.targetUuid().equals(target.getUniqueId())) {
            target.sendMessage(messages.component("duel.request-missing", Map.of()));
            return;
        }

        Player challenger = Bukkit.getPlayer(request.challengerUuid());
        if (challenger == null) {
            target.sendMessage(messages.component("duel.challenger-offline", Map.of()));
            return;
        }

        if (isInDuel(challenger.getUniqueId()) || isInDuel(target.getUniqueId())) {
            target.sendMessage(messages.component("duel.busy", Map.of()));
            return;
        }

        arenaRepository.find(request.arenaName()).whenComplete((arenaOptional, throwable) -> Scheduler.sync(plugin, () -> {
            if (throwable != null || arenaOptional.isEmpty()) {
                target.sendMessage(messages.component("arena.not-found", Map.of("arena", request.arenaName())));
                return;
            }
            start(challenger, target, arenaOptional.get(), request.wager());
        }));
    }

    public void decline(Player target, UUID requestId) {
        DuelRequest request = pendingRequests.remove(requestId);
        if (request == null || !request.targetUuid().equals(target.getUniqueId())) {
            target.sendMessage(messages.component("duel.request-missing", Map.of()));
            return;
        }

        Player challenger = Bukkit.getPlayer(request.challengerUuid());
        target.sendMessage(messages.component("duel.declined-target", Map.of()));
        if (challenger != null) {
            challenger.sendMessage(messages.component("duel.declined-challenger", Map.of("player", target.getName())));
        }
    }

    public boolean isInDuel(UUID playerUuid) {
        return activeDuelsByPlayer.containsKey(playerUuid);
    }

    public Optional<ActiveDuel> activeDuel(UUID playerUuid) {
        return Optional.ofNullable(activeDuelsByPlayer.get(playerUuid));
    }

    public String debugState(Player player) {
        ActiveDuel duel = activeDuelsByPlayer.get(player.getUniqueId());
        if (duel == null) {
            return player.getName() + " is not in a duel";
        }

        UUID opponentUuid = duel.opponentOf(player.getUniqueId());
        Player opponent = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
        return player.getName()
                + " is in arena=" + duel.arenaName()
                + ", wager=" + formatWager(duel.wager())
                + ", opponent=" + (opponent == null ? opponentUuid : opponent.getName());
    }

    public boolean areOpponents(UUID first, UUID second) {
        ActiveDuel duel = activeDuelsByPlayer.get(first);
        return duel != null && duel.contains(second);
    }

    public void forfeit(Player loser) {
        ActiveDuel duel = activeDuelsByPlayer.get(loser.getUniqueId());
        if (duel == null) {
            loser.sendMessage(messages.component("duel.not-in-duel", Map.of()));
            return;
        }

        Player winner = Bukkit.getPlayer(duel.opponentOf(loser.getUniqueId()));
        if (winner == null) {
            refundAndEnd(duel, "duel.cancelled");
            return;
        }

        loser.sendMessage(messages.component("duel.forfeit-loser", Map.of("winner", winner.getName())));
        winner.sendMessage(messages.component("duel.forfeit-winner", Map.of("loser", loser.getName())));
        endForWinner(winner, loser);
    }

    public void endForWinner(Player winner, Player loser) {
        ActiveDuel duel = activeDuelsByPlayer.remove(winner.getUniqueId());
        if (duel == null) {
            duel = activeDuelsByPlayer.remove(loser.getUniqueId());
        }
        if (duel == null) {
            return;
        }

        activeDuelsByPlayer.remove(duel.firstPlayerUuid());
        activeDuelsByPlayer.remove(duel.secondPlayerUuid());

        double prize = duel.wager() * 2.0D;
        if (prize > 0) {
            economy.deposit(winner, prize);
        }
        Component broadcast = messages.component("duel.broadcast-win", Map.of(
                "winner", winner.getName(),
                "loser", loser.getName(),
                "arena", duel.arenaName(),
                "amount", formatWager(prize)
        ));
        Bukkit.getOnlinePlayers().forEach(player -> player.sendMessage(broadcast));
    }

    public void refundAndEnd(ActiveDuel duel, String reasonKey) {
        activeDuelsByPlayer.remove(duel.firstPlayerUuid());
        activeDuelsByPlayer.remove(duel.secondPlayerUuid());
        if (duel.wager() > 0) {
            refund(Bukkit.getOfflinePlayer(duel.firstPlayerUuid()), duel.wager());
            refund(Bukkit.getOfflinePlayer(duel.secondPlayerUuid()), duel.wager());
        }
        for (UUID playerUuid : new UUID[] { duel.firstPlayerUuid(), duel.secondPlayerUuid() }) {
            Player player = Bukkit.getPlayer(playerUuid);
            if (player != null) {
                player.sendMessage(messages.component(reasonKey, Map.of()));
            }
        }
    }

    public void shutdown() {
        pendingRequests.clear();
        for (ActiveDuel duel : activeDuelsByPlayer.values().stream().distinct().toList()) {
            if (duel.wager() > 0) {
                refund(Bukkit.getOfflinePlayer(duel.firstPlayerUuid()), duel.wager());
                refund(Bukkit.getOfflinePlayer(duel.secondPlayerUuid()), duel.wager());
            }
        }
        activeDuelsByPlayer.clear();
    }

    private void start(Player challenger, Player target, Arena arena, double wager) {
        if (!arena.isComplete()) {
            target.sendMessage(messages.component("arena.incomplete", Map.of("arena", arena.name())));
            return;
        }
        if (wager > 0 && !economy.has(challenger, wager)) {
            target.sendMessage(messages.component("duel.no-money-other", Map.of("player", challenger.getName())));
            return;
        }
        if (wager > 0 && !economy.has(target, wager)) {
            target.sendMessage(messages.component("duel.no-money-self", Map.of("amount", economy.format(wager))));
            challenger.sendMessage(messages.component("duel.no-money-other", Map.of("player", target.getName())));
            return;
        }

        if (wager > 0) {
            EconomyResponse challengerWithdraw = economy.withdraw(challenger, wager);
            if (!challengerWithdraw.transactionSuccess()) {
                challenger.sendMessage(Component.text(challengerWithdraw.errorMessage, NamedTextColor.RED));
                return;
            }

            EconomyResponse targetWithdraw = economy.withdraw(target, wager);
            if (!targetWithdraw.transactionSuccess()) {
                refund(challenger, wager);
                target.sendMessage(Component.text(targetWithdraw.errorMessage, NamedTextColor.RED));
                return;
            }
        }

        ActiveDuel duel = new ActiveDuel(challenger.getUniqueId(), target.getUniqueId(), arena.name(), wager, Instant.now());
        activeDuelsByPlayer.put(challenger.getUniqueId(), duel);
        activeDuelsByPlayer.put(target.getUniqueId(), duel);
        arenaRepository.incrementDuelsHosted(arena.name());

        challenger.teleport(arena.spawnOne());
        target.teleport(arena.spawnTwo());

        Component startMessage = messages.component("duel.started", Map.of(
                "arena", arena.name(),
                "amount", formatWager(wager)
        ));
        challenger.sendMessage(startMessage);
        target.sendMessage(startMessage);
    }

    private void refund(OfflinePlayer player, double amount) {
        economy.deposit(player, amount);
    }

    private String formatWager(double amount) {
        if (amount <= 0) {
            return "No Wager";
        }
        return economy.format(amount);
    }

    private void expireOldRequests() {
        Duration expiry = Duration.ofSeconds(plugin.getConfig().getLong("duels.request-expire-seconds", 60L));
        Instant cutoff = Instant.now().minus(expiry);
        pendingRequests.values().removeIf(request -> request.createdAt().isBefore(cutoff));
    }
}
