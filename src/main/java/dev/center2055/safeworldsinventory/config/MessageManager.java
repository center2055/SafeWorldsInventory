package dev.center2055.safeworldsinventory.config;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads {@code messages.yml} and resolves keys with simple {placeholder}
 * substitution. Falls back to the key itself if a message is missing, so a
 * typo never crashes anything.
 */
public final class MessageManager {

    private final SafeWorldsInventoryPlugin plugin;
    private final File file;
    private FileConfiguration messages;
    private volatile String prefix = "";

    public MessageManager(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "messages.yml");
    }

    public void load() {
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        this.messages = YamlConfiguration.loadConfiguration(file);
        this.prefix = messages.getString("prefix", "");
    }

    public void reload() {
        load();
    }

    /** Raw '&'-coded string for a key, or the key itself if missing. */
    public String raw(String key) {
        String value = messages.getString(key);
        return value != null ? value : key;
    }

    /** Resolve a key with placeholders into a '&'-coded string (no prefix). */
    public String format(String key, Map<String, String> placeholders) {
        String value = raw(key);
        if (placeholders != null) {
            for (Map.Entry<String, String> e : placeholders.entrySet()) {
                value = value.replace("{" + e.getKey() + "}", e.getValue());
            }
        }
        return value;
    }

    /** Send a prefixed message to a sender. */
    public void send(CommandSender to, String key, Map<String, String> placeholders) {
        Component component = Text.of(prefix + format(key, placeholders));
        to.sendMessage(component);
    }

    public void send(CommandSender to, String key) {
        send(to, key, Map.of());
    }

    /** Build a single-placeholder map quickly. */
    public static Map<String, String> p(String k1, String v1) {
        Map<String, String> m = new HashMap<>(2);
        m.put(k1, v1);
        return m;
    }

    public static Map<String, String> p(String k1, String v1, String k2, String v2) {
        Map<String, String> m = new HashMap<>(4);
        m.put(k1, v1);
        m.put(k2, v2);
        return m;
    }

    public static Map<String, String> p(String k1, String v1, String k2, String v2,
                                         String k3, String v3) {
        Map<String, String> m = new HashMap<>(6);
        m.put(k1, v1);
        m.put(k2, v2);
        m.put(k3, v3);
        return m;
    }

    public String prefix() {
        return prefix;
    }
}
