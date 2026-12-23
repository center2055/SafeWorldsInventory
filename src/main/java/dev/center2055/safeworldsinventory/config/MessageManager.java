package dev.center2055.safeworldsinventory.config;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Loads {@code messages.yml} and resolves keys with simple {placeholder} substitution. Messages the
 * file does not have (for example after an update) fall back to the ones shipped in the jar.
 */
public final class MessageManager {

    private final SafeWorldsInventoryPlugin plugin;
    private final File file;
    private volatile YamlConfiguration messages = new YamlConfiguration();

    public MessageManager(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "messages.yml");
    }

    public void load() {
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().warning("messages.yml could not be read, using the built-in messages: " + e.getMessage());
            loaded = new YamlConfiguration();
        }
        try (InputStream in = plugin.getResource("messages.yml")) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException e) {
            plugin.getLogger().warning("Built-in messages are missing: " + e.getMessage());
        }
        this.messages = loaded;
    }

    /** Raw '&'-coded string for a key, or the key itself if missing. */
    public String raw(String key) {
        String value = messages.getString(key);
        return value != null ? value : key;
    }

    /** Resolve a key with placeholders into a '&'-coded string (no prefix). */
    public String format(String key, Map<String, String> placeholders) {
        String value = raw(key);
        for (Map.Entry<String, String> e : placeholders.entrySet()) {
            value = value.replace("{" + e.getKey() + "}", String.valueOf(e.getValue()));
        }
        return value;
    }

    /** Send a prefixed message to a sender. */
    public void send(CommandSender to, String key, Map<String, String> placeholders) {
        to.sendMessage(Text.of(prefix() + format(key, placeholders)));
    }

    public void send(CommandSender to, String key) {
        send(to, key, Map.of());
    }

    public static Map<String, String> p(String k1, String v1) {
        return Map.of(k1, String.valueOf(v1));
    }

    public static Map<String, String> p(String k1, String v1, String k2, String v2) {
        return Map.of(k1, String.valueOf(v1), k2, String.valueOf(v2));
    }

    public static Map<String, String> p(String k1, String v1, String k2, String v2, String k3, String v3) {
        return Map.of(k1, String.valueOf(v1), k2, String.valueOf(v2), k3, String.valueOf(v3));
    }

    public String prefix() {
        String prefix = messages.getString("prefix");
        return prefix != null ? prefix : "";
    }
}
