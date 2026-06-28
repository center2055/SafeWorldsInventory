package dev.center2055.safeworldsinventory.config;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads, exposes and persists {@code config.yml}. It is the single source of
 * truth for every configurable value, including group definitions and the
 * world &rarr; group mapping.
 *
 * <p>Hot-path reads (enabled/panic flags, separation toggles, the world&rarr;group
 * map) are served from immutable {@code volatile} snapshots so listeners on any
 * thread (including Folia region threads) can read them without locking. Writes
 * are synchronized and rebuild the snapshots atomically.
 */
public final class ConfigManager {

    private final SafeWorldsInventoryPlugin plugin;
    private final File configFile;

    private FileConfiguration config; // guarded by `this`

    // Immutable snapshots, published via volatile.
    private volatile boolean enabled;
    private volatile boolean panic;
    private volatile boolean debug;
    private volatile String defaultGroup = "default";
    private volatile FirstEntryBehavior firstEntryDefault = FirstEntryBehavior.REQUIRE_ADMIN_CHOICE;
    private volatile SeparationSettings separation = SeparationSettings.from(null);
    private volatile SafetySettings safety = SafetySettings.from(null);
    private volatile WorldManagementSettings worldManagement = WorldManagementSettings.from(null);
    private volatile StorageSettings storage = StorageSettings.from(null);
    private volatile Map<String, String> worldGroups = Collections.emptyMap();

    public ConfigManager(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
        this.configFile = new File(plugin.getDataFolder(), "config.yml");
    }

    /** Load (writing defaults if absent) and rebuild all snapshots. */
    public synchronized void load() {
        if (!configFile.exists()) {
            plugin.saveResource("config.yml", false);
        }
        this.config = YamlConfiguration.loadConfiguration(configFile);
        rebuildSnapshots();
    }

    /** Re-read the file from disk safely. */
    public synchronized void reload() {
        this.config = YamlConfiguration.loadConfiguration(configFile);
        rebuildSnapshots();
    }

    private void rebuildSnapshots() {
        this.enabled = config.getBoolean("enabled", false);
        this.panic = config.getBoolean("panic-mode", false);
        this.debug = config.getBoolean("debug", false);
        this.defaultGroup = config.getString("default-group", "default");
        this.firstEntryDefault = FirstEntryBehavior.parse(
                config.getString("first-entry-behavior.default", "REQUIRE_ADMIN_CHOICE"));
        this.separation = SeparationSettings.from(config.getConfigurationSection("separate"));
        this.safety = SafetySettings.from(config.getConfigurationSection("safety"));
        this.worldManagement = WorldManagementSettings.from(config.getConfigurationSection("world-management"));
        this.storage = StorageSettings.from(config.getConfigurationSection("storage"));

        Map<String, String> wg = new LinkedHashMap<>();
        ConfigurationSection sec = config.getConfigurationSection("world-groups");
        if (sec != null) {
            for (String world : sec.getKeys(false)) {
                String group = sec.getString(world);
                if (group != null && !group.isBlank()) {
                    wg.put(world, group);
                }
            }
        }
        this.worldGroups = Collections.unmodifiableMap(wg);
    }

    private synchronized void save() {
        try {
            config.save(configFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save config.yml: " + e.getMessage());
        }
    }

    // ----- hot-path reads (lock-free) -------------------------------------

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isPanic() {
        return panic;
    }

    /** @return true only when switching should actually run. */
    public boolean isActive() {
        return enabled && !panic;
    }

    public boolean isDebug() {
        return debug;
    }

    public String defaultGroup() {
        return defaultGroup;
    }

    public FirstEntryBehavior firstEntryDefault() {
        return firstEntryDefault;
    }

    /**
     * Effective first-entry behaviour for a group: a per-group override under
     * {@code groups.<group>.first-entry-behavior} if present, otherwise the
     * global default. This is what arms a group for switching.
     */
    public FirstEntryBehavior firstEntryFor(String group) {
        String raw = getString("groups." + group + ".first-entry-behavior", null);
        return raw != null ? FirstEntryBehavior.parse(raw) : firstEntryDefault();
    }

    /** Set (or clear, with null) a group's first-entry override. */
    public synchronized void setFirstEntryFor(String group, FirstEntryBehavior behavior) {
        set("groups." + group + ".first-entry-behavior", behavior == null ? null : behavior.name());
    }

    public SeparationSettings separation() {
        return separation;
    }

    public SafetySettings safety() {
        return safety;
    }

    public WorldManagementSettings worldManagement() {
        return worldManagement;
    }

    public StorageSettings storage() {
        return storage;
    }

    /** Immutable copy of the world &rarr; group mapping. */
    public Map<String, String> worldGroups() {
        return worldGroups;
    }

    // ----- mutations (synchronized, persisted) ----------------------------

    public synchronized void setEnabled(boolean value) {
        config.set("enabled", value);
        save();
        rebuildSnapshots();
    }

    public synchronized void setPanic(boolean value) {
        config.set("panic-mode", value);
        save();
        rebuildSnapshots();
    }

    public synchronized void setWorldGroup(String world, String group) {
        config.set("world-groups." + world, group);
        save();
        rebuildSnapshots();
    }

    public synchronized void removeWorldGroup(String world) {
        config.set("world-groups." + world, null);
        save();
        rebuildSnapshots();
    }

    /**
     * Generic typed setter used by the Settings GUI. Updates the runtime value
     * immediately, persists it, and rebuilds the affected snapshots.
     */
    public synchronized void set(String path, Object value) {
        config.set(path, value);
        save();
        rebuildSnapshots();
    }

    public synchronized boolean getBoolean(String path, boolean def) {
        return config.getBoolean(path, def);
    }

    public synchronized int getInt(String path, int def) {
        return config.getInt(path, def);
    }

    public synchronized String getString(String path, String def) {
        return config.getString(path, def);
    }

    /**
     * Direct access to the underlying configuration section. Used only by the
     * group/world services that need to enumerate the {@code groups} section.
     * Callers must not mutate the returned section without going through
     * {@link #set} / {@link #save}.
     */
    public synchronized ConfigurationSection rawSection(String path) {
        return config.getConfigurationSection(path);
    }

    public synchronized ConfigurationSection createSection(String path) {
        ConfigurationSection existing = config.getConfigurationSection(path);
        if (existing != null) {
            return existing;
        }
        return config.createSection(path);
    }
}
