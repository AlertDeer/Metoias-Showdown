package com.metoia.showdown.message;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class MessageService {
    private final JavaPlugin plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public MessageService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public Component component(String key, Map<String, String> placeholders) {
        return miniMessage.deserialize(apply(text(key), placeholders));
    }

    public String plain(String key, Map<String, String> placeholders) {
        return apply(text(key), placeholders).replaceAll("<[^>]+>", "");
    }

    public String text(String key) {
        FileConfiguration config = plugin.getConfig();
        return config.getString("messages." + key, "<red>Missing message: " + key);
    }

    private String apply(String input, Map<String, String> placeholders) {
        String result = input;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }
}
