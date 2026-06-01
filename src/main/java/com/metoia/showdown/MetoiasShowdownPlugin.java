package com.metoia.showdown;

import com.metoia.showdown.arena.ArenaRepository;
import com.metoia.showdown.command.ArenaCommand;
import com.metoia.showdown.command.DuelCommand;
import com.metoia.showdown.database.Database;
import com.metoia.showdown.duel.DuelManager;
import com.metoia.showdown.economy.EconomyService;
import com.metoia.showdown.gui.MenuManager;
import com.metoia.showdown.listener.DuelListener;
import com.metoia.showdown.listener.MenuListener;
import com.metoia.showdown.message.MessageService;
import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

public final class MetoiasShowdownPlugin extends JavaPlugin {
    private Database database;
    private ArenaRepository arenaRepository;
    private EconomyService economyService;
    private MessageService messages;
    private DuelManager duelManager;
    private MenuManager menuManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        messages = new MessageService(this);
        economyService = new EconomyService(this);
        if (!economyService.setup()) {
            getLogger().severe("Vault economy provider was not found. Install Vault and EssentialsX Economy.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        database = new Database(this);
        database.initialize();
        arenaRepository = new ArenaRepository(this, database);
        duelManager = new DuelManager(this, arenaRepository, economyService, messages);
        menuManager = new MenuManager(this, arenaRepository, duelManager, messages);

        DuelCommand duelCommand = new DuelCommand(menuManager, duelManager, messages);
        Objects.requireNonNull(getCommand("duel"), "duel command missing from plugin.yml").setExecutor(duelCommand);

        ArenaCommand arenaCommand = new ArenaCommand(this, arenaRepository, messages);
        Objects.requireNonNull(getCommand("arena"), "arena command missing from plugin.yml").setExecutor(arenaCommand);
        Objects.requireNonNull(getCommand("arena"), "arena command missing from plugin.yml").setTabCompleter(arenaCommand);

        getServer().getPluginManager().registerEvents(new MenuListener(menuManager), this);
        getServer().getPluginManager().registerEvents(new DuelListener(this, arenaRepository, duelManager, messages), this);

        getLogger().info("Metoia's Showdown enabled.");
    }

    @Override
    public void onDisable() {
        if (duelManager != null) {
            duelManager.shutdown();
        }
        if (database != null) {
            database.shutdown();
        }
    }
}
