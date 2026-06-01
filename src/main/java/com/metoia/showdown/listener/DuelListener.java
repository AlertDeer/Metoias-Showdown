package com.metoia.showdown.listener;

import com.metoia.showdown.arena.ArenaRepository;
import com.metoia.showdown.duel.DuelManager;
import com.metoia.showdown.message.MessageService;
import com.metoia.showdown.model.ActiveDuel;
import com.metoia.showdown.model.Arena;
import java.util.Map;
import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.projectiles.ProjectileSource;

public final class DuelListener implements Listener {
    private final JavaPlugin plugin;
    private final ArenaRepository arenaRepository;
    private final DuelManager duelManager;
    private final MessageService messages;

    public DuelListener(JavaPlugin plugin, ArenaRepository arenaRepository, DuelManager duelManager, MessageService messages) {
        this.plugin = plugin;
        this.arenaRepository = arenaRepository;
        this.duelManager = duelManager;
        this.messages = messages;
        arenaRepository.list();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }

        Player attacker = resolvePlayer(event.getDamager());
        if (attacker == null) {
            return;
        }

        logDamage("HIGHEST", event, attacker, victim);

        if (duelManager.areOpponents(attacker.getUniqueId(), victim.getUniqueId())) {
            allowDuelDamage(event, attacker, victim);
            return;
        }

        if (!plugin.getConfig().getBoolean("duels.block-non-duel-pvp", true)) {
            return;
        }

        event.setCancelled(true);
        attacker.sendMessage(messages.component("duel.protected-arena", Map.of()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onDamageMonitor(EntityDamageByEntityEvent event) {
        if (!plugin.getConfig().getBoolean("duels.debug-damage-events", false)
                || !(event.getEntity() instanceof Player victim)) {
            return;
        }

        Player attacker = resolvePlayer(event.getDamager());
        if (attacker == null) {
            return;
        }

        logDamage("MONITOR", event, attacker, victim);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!duelManager.isInDuel(event.getPlayer().getUniqueId())) {
            return;
        }
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN) {
            return;
        }
        event.setCancelled(true);
        event.getPlayer().sendMessage(messages.component("duel.no-teleport", Map.of()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!duelManager.isInDuel(event.getPlayer().getUniqueId())) {
            return;
        }
        if (event.getPlayer().hasPermission("metoiasshowdown.admin")) {
            return;
        }
        if (event.getMessage().toLowerCase().startsWith("/duel forfeit")) {
            return;
        }

        event.setCancelled(true);
        event.getPlayer().sendMessage(messages.component("duel.no-command", Map.of()));
    }

    private void logDamage(String phase, EntityDamageByEntityEvent event, Player attacker, Player victim) {
        if (!plugin.getConfig().getBoolean("duels.debug-damage-events", false)) {
            return;
        }

        plugin.getLogger().info("Duel damage debug [" + phase + "]: attacker=" + attacker.getName()
                + ", attackerInDuel=" + duelManager.isInDuel(attacker.getUniqueId())
                + ", victim=" + victim.getName()
                + ", victimInDuel=" + duelManager.isInDuel(victim.getUniqueId())
                + ", areOpponents=" + duelManager.areOpponents(attacker.getUniqueId(), victim.getUniqueId())
                + ", world=" + victim.getWorld().getName()
                + ", cancelled=" + event.isCancelled()
                + ", damage=" + event.getDamage()
                + ", cause=" + event.getCause());
    }

    private void allowDuelDamage(EntityDamageByEntityEvent event, Player attacker, Player victim) {
        if (!plugin.getConfig().getBoolean("duels.force-duel-pvp", true)) {
            return;
        }

        event.setCancelled(false);
        victim.setNoDamageTicks(0);
        if (event.getDamage() <= 0.0D) {
            event.setDamage(plugin.getConfig().getDouble("duels.minimum-forced-damage", 1.0D));
        }

        if (plugin.getConfig().getBoolean("duels.debug-damage-events", false)) {
            plugin.getLogger().info("Allowed duel damage: attacker=" + attacker.getName()
                    + ", victim=" + victim.getName()
                    + ", damage=" + event.getDamage());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player loser = event.getEntity();
        ActiveDuel duel = duelManager.activeDuel(loser.getUniqueId()).orElse(null);
        if (duel == null) {
            return;
        }

        event.setKeepInventory(true);
        event.setKeepLevel(true);
        event.getDrops().clear();
        event.setDroppedExp(0);

        Player winner = Bukkit.getPlayer(duel.opponentOf(loser.getUniqueId()));
        if (winner != null) {
            Bukkit.getScheduler().runTask(plugin, () -> duelManager.endForWinner(winner, loser));
        } else {
            duelManager.refundAndEnd(duel, "duel.cancelled");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player loser = event.getPlayer();
        ActiveDuel duel = duelManager.activeDuel(loser.getUniqueId()).orElse(null);
        if (duel == null) {
            return;
        }

        Player winner = Bukkit.getPlayer(duel.opponentOf(loser.getUniqueId()));
        if (winner != null) {
            duelManager.endForWinner(winner, loser);
        } else {
            duelManager.refundAndEnd(duel, "duel.cancelled");
        }
    }

    private Player resolvePlayer(Entity entity) {
        if (entity instanceof Player player) {
            return player;
        }
        if (entity instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player player) {
                return player;
            }
        }
        return null;
    }

    private Optional<Arena> arenaAt(Location location) {
        double radius = plugin.getConfig().getDouble("arenas.protection-radius", 48.0D);
        double radiusSquared = radius * radius;
        for (Arena arena : arenaRepository.cachedArenas()) {
            if (near(location, arena.spawnOne(), radiusSquared) || near(location, arena.spawnTwo(), radiusSquared)) {
                return Optional.of(arena);
            }
        }
        return Optional.empty();
    }

    private boolean near(Location location, Location spawn, double radiusSquared) {
        if (spawn == null || location.getWorld() == null || !location.getWorld().equals(spawn.getWorld())) {
            return false;
        }
        return location.distanceSquared(spawn) <= radiusSquared;
    }
}
