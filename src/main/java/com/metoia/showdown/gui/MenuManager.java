package com.metoia.showdown.gui;

import com.metoia.showdown.arena.ArenaRepository;
import com.metoia.showdown.duel.DuelManager;
import com.metoia.showdown.message.MessageService;
import com.metoia.showdown.model.Arena;
import com.metoia.showdown.util.Scheduler;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

public final class MenuManager {
    private static final int PAGE_SIZE = 45;

    private final JavaPlugin plugin;
    private final ArenaRepository arenaRepository;
    private final DuelManager duelManager;
    private final MessageService messages;
    private final Map<UUID, DuelSetup> setups = new HashMap<>();
    private final Map<UUID, List<UUID>> targetPages = new HashMap<>();
    private final Map<UUID, List<Arena>> arenaPages = new HashMap<>();

    public MenuManager(JavaPlugin plugin, ArenaRepository arenaRepository, DuelManager duelManager, MessageService messages) {
        this.plugin = plugin;
        this.arenaRepository = arenaRepository;
        this.duelManager = duelManager;
        this.messages = messages;
    }

    public void openTargets(Player player, int page) {
        DuelSetup setup = new DuelSetup();
        setups.put(player.getUniqueId(), setup);

        List<UUID> targets = Bukkit.getOnlinePlayers().stream()
                .filter(candidate -> !candidate.getUniqueId().equals(player.getUniqueId()))
                .map(Player::getUniqueId)
                .toList();
        targetPages.put(player.getUniqueId(), targets);

        ShowdownMenuHolder holder = new ShowdownMenuHolder(MenuType.TARGETS, page);
        Inventory inventory = createInventory(holder, "Select Opponent");
        fillPaged(inventory, page, targets.size(), slot -> {
            Player target = Bukkit.getPlayer(targets.get(slot));
            return target == null ? null : item(Material.PLAYER_HEAD, target.getName(), List.of("Challenge this player"));
        });
        addNavigation(inventory, page, targets.size());
        player.openInventory(inventory);
    }

    public void openWagers(Player player) {
        ShowdownMenuHolder holder = new ShowdownMenuHolder(MenuType.WAGERS, 0);
        Inventory inventory = createInventory(holder, "Select Wager");
        List<Double> wagers = plugin.getConfig().getDoubleList("duels.wager-presets");
        for (int index = 0; index < Math.min(wagers.size(), PAGE_SIZE); index++) {
            double wager = wagers.get(index);
            Material material = wager <= 0 ? Material.FEATHER : Material.GOLD_INGOT;
            inventory.setItem(index, item(material, formatWager(wager), List.of("Set wager to " + formatWager(wager))));
        }
        player.openInventory(inventory);
    }

    public void openArenas(Player player, int page) {
        arenaRepository.list().whenComplete((arenas, throwable) -> Scheduler.sync(plugin, () -> {
            if (throwable != null) {
                player.sendMessage(messages.component("general.database-error", Map.of()));
                return;
            }

            arenaPages.put(player.getUniqueId(), arenas);
            ShowdownMenuHolder holder = new ShowdownMenuHolder(MenuType.ARENAS, page);
            Inventory inventory = createInventory(holder, "Select Arena");
            fillPaged(inventory, page, arenas.size(), slot -> {
                Arena arena = arenas.get(slot);
                OfflinePlayer owner = Bukkit.getOfflinePlayer(arena.ownerUuid());
                return item(arena.isComplete() ? Material.IRON_SWORD : Material.BARRIER, arena.name(), List.of(
                        "Owner: " + owner.getName(),
                        "Duels hosted: " + arena.totalDuelsHosted(),
                        arena.isComplete() ? "Select this arena" : "Arena needs both spawns"
                ));
            });
            addNavigation(inventory, page, arenas.size());
            player.openInventory(inventory);
        }));
    }

    public void openConfirm(Player player) {
        DuelSetup setup = setups.get(player.getUniqueId());
        if (setup == null || setup.targetUuid() == null || setup.arenaName() == null || !setup.wagerSelected()) {
            player.closeInventory();
            player.sendMessage(messages.component("duel.setup-invalid", Map.of()));
            return;
        }

        Player target = Bukkit.getPlayer(setup.targetUuid());
        ShowdownMenuHolder holder = new ShowdownMenuHolder(MenuType.CONFIRM, 0);
        Inventory inventory = createInventory(holder, "Confirm Duel");
        inventory.setItem(11, item(Material.PLAYER_HEAD, target == null ? "Offline player" : target.getName(), List.of("Opponent")));
        inventory.setItem(13, item(setup.wager() <= 0 ? Material.FEATHER : Material.GOLD_BLOCK, formatWager(setup.wager()), List.of("Wager from each player")));
        inventory.setItem(15, item(Material.IRON_SWORD, setup.arenaName(), List.of("Arena")));
        inventory.setItem(30, item(Material.LIME_CONCRETE, "Confirm", List.of("Send duel request")));
        inventory.setItem(32, item(Material.RED_CONCRETE, "Cancel", List.of("Cancel setup")));
        player.openInventory(inventory);
    }

    public void handleClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getInventory().getHolder() instanceof ShowdownMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getInventory()) {
            return;
        }

        int slot = event.getRawSlot();
        if (slot == 45) {
            openPage(player, holder.type(), Math.max(0, holder.page() - 1));
            return;
        }
        if (slot == 53) {
            openPage(player, holder.type(), holder.page() + 1);
            return;
        }
        if (slot < 0 || slot >= PAGE_SIZE) {
            handleConfirmClick(player, holder, slot);
            return;
        }

        switch (holder.type()) {
            case TARGETS -> chooseTarget(player, holder.page(), slot);
            case WAGERS -> chooseWager(player, slot);
            case ARENAS -> chooseArena(player, holder.page(), slot);
            case CONFIRM -> handleConfirmClick(player, holder, slot);
        }
    }

    private void chooseTarget(Player player, int page, int slot) {
        List<UUID> targets = targetPages.getOrDefault(player.getUniqueId(), List.of());
        int index = page * PAGE_SIZE + slot;
        if (index >= targets.size()) {
            return;
        }
        setups.computeIfAbsent(player.getUniqueId(), ignored -> new DuelSetup()).targetUuid(targets.get(index));
        openWagers(player);
    }

    private void chooseWager(Player player, int slot) {
        List<Double> wagers = plugin.getConfig().getDoubleList("duels.wager-presets");
        if (slot >= wagers.size()) {
            return;
        }
        setups.computeIfAbsent(player.getUniqueId(), ignored -> new DuelSetup()).wager(wagers.get(slot));
        openArenas(player, 0);
    }

    private void chooseArena(Player player, int page, int slot) {
        List<Arena> arenas = arenaPages.getOrDefault(player.getUniqueId(), List.of());
        int index = page * PAGE_SIZE + slot;
        if (index >= arenas.size() || !arenas.get(index).isComplete()) {
            return;
        }
        setups.computeIfAbsent(player.getUniqueId(), ignored -> new DuelSetup()).arenaName(arenas.get(index).name());
        openConfirm(player);
    }

    private void handleConfirmClick(Player player, ShowdownMenuHolder holder, int slot) {
        if (holder.type() != MenuType.CONFIRM) {
            return;
        }
        if (slot == 32) {
            setups.remove(player.getUniqueId());
            player.closeInventory();
            return;
        }
        if (slot != 30) {
            return;
        }

        DuelSetup setup = setups.remove(player.getUniqueId());
        player.closeInventory();
        if (setup == null) {
            player.sendMessage(messages.component("duel.setup-invalid", Map.of()));
            return;
        }
        Player target = Bukkit.getPlayer(setup.targetUuid());
        if (target == null) {
            player.sendMessage(messages.component("duel.target-offline", Map.of()));
            return;
        }
        arenaRepository.find(setup.arenaName()).whenComplete((arenaOptional, throwable) -> Scheduler.sync(plugin, () -> {
            if (throwable != null || arenaOptional.isEmpty()) {
                player.sendMessage(messages.component("arena.not-found", Map.of("arena", setup.arenaName())));
                return;
            }
            duelManager.sendRequest(player, target, arenaOptional.get(), setup.wager());
        }));
    }

    private void openPage(Player player, MenuType type, int page) {
        if (type == MenuType.TARGETS) {
            openTargets(player, page);
        } else if (type == MenuType.ARENAS) {
            openArenas(player, page);
        }
    }

    private Inventory createInventory(ShowdownMenuHolder holder, String title) {
        Inventory inventory = Bukkit.createInventory(holder, 54, Component.text(title, NamedTextColor.DARK_AQUA));
        holder.setInventory(inventory);
        return inventory;
    }

    private void fillPaged(Inventory inventory, int page, int total, ItemFactory factory) {
        int start = page * PAGE_SIZE;
        for (int slot = 0; slot < PAGE_SIZE && start + slot < total; slot++) {
            ItemStack item = factory.create(start + slot);
            if (item != null) {
                inventory.setItem(slot, item);
            }
        }
    }

    private void addNavigation(Inventory inventory, int page, int total) {
        if (page > 0) {
            inventory.setItem(45, item(Material.ARROW, "Previous", List.of("Go back one page")));
        }
        if ((page + 1) * PAGE_SIZE < total) {
            inventory.setItem(53, item(Material.ARROW, "Next", List.of("Go forward one page")));
        }
    }

    private ItemStack item(Material material, String name, List<String> loreLines) {
        ItemStack itemStack = new ItemStack(material);
        ItemMeta meta = itemStack.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.GOLD));
        List<Component> lore = new ArrayList<>();
        for (String line : loreLines) {
            lore.add(Component.text(line, NamedTextColor.GRAY));
        }
        meta.lore(lore);
        itemStack.setItemMeta(meta);
        return itemStack;
    }

    private String trim(double value) {
        if (value == Math.rint(value)) {
            return Long.toString(Math.round(value));
        }
        return Double.toString(value);
    }

    private String formatWager(double value) {
        if (value <= 0) {
            return "No Wager";
        }
        return "$" + trim(value);
    }

    @FunctionalInterface
    private interface ItemFactory {
        ItemStack create(int index);
    }
}
