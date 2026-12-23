package dev.center2055.safeworldsinventory.config;

import dev.center2055.safeworldsinventory.group.GroupInfo;
import dev.center2055.safeworldsinventory.util.AtomicFiles;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Loads, exposes and persists {@code config.yml}, the single source of truth for every setting,
 * the group definitions and the world to group mapping.
 *
 * <p>Reads are served from one immutable snapshot, so any thread (including Folia region threads)
 * can read without locking. Writes are synchronized and publish a new snapshot.
 *
 * <p>A config.yml that cannot be parsed is never overwritten: on reload the previous settings stay
 * active, on startup the plugin stays passive until the file is fixed.
 */
public final class ConfigManager {

    private record Snapshot(boolean enabled, boolean panic, boolean debug, String defaultGroup,
                            FirstEntryBehavior firstEntryDefault, SeparationSettings separation,
                            SafetySettings safety, WorldManagementSettings worldManagement,
                            StorageSettings storage, Map<String, String> worldGroups,
                            Map<String, GroupInfo> groups) {
    }

    private final File configFile;
    private final Supplier<InputStream> bundled;
    private final Logger logger;

    private YamlConfiguration config; // guarded by `this`
    private volatile Snapshot now;
    private volatile String broken;
    private boolean everLoaded; // guarded by `this`

    /** @param bundled opens the default config.yml shipped in the jar */
    public ConfigManager(File configFile, Supplier<InputStream> bundled, Logger logger) {
        this.configFile = configFile;
        this.bundled = bundled;
        this.logger = logger;
        this.config = new YamlConfiguration();
        this.now = snapshot(config);
    }

    /**
     * Read config.yml, writing the default file first if there is none.
     *
     * @return null on success, otherwise why the file could not be read
     */
    public synchronized String load() {
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            if (!configFile.exists()) {
                try (InputStream in = bundled.get()) {
                    AtomicFiles.writeString(configFile.toPath(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
            loaded.loadFromString(Files.readString(configFile.toPath(), StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException e) {
            String reason = String.valueOf(e.getMessage()).lines().findFirst().orElse("unreadable file");
            logger.severe("config.yml could not be read and was left untouched: " + e.getMessage());
            if (!everLoaded) {
                broken = reason;
            }
            return reason;
        }
        loaded.setDefaults(bundledDefaults());
        config = loaded;
        broken = null;
        everLoaded = true;
        now = snapshot(config);
        return null;
    }

    private YamlConfiguration bundledDefaults() {
        try (InputStream in = bundled.get()) {
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return new YamlConfiguration();
        }
    }

    /** Why config.yml could not be read at startup, or null if it is fine. */
    public String brokenReason() {
        return broken;
    }

    private static Snapshot snapshot(YamlConfiguration c) {
        String defaultGroup = c.getString("default-group", "default");
        if (defaultGroup.isBlank()) {
            defaultGroup = "default";
        }
        Map<String, String> worldGroups = new LinkedHashMap<>();
        ConfigurationSection mapping = c.getConfigurationSection("world-groups");
        if (mapping != null) {
            // Deep keys: YAML paths split on '.', so a world called "my.world" is stored nested.
            for (String world : mapping.getKeys(true)) {
                if (mapping.isConfigurationSection(world)) {
                    continue;
                }
                String group = mapping.getString(world);
                if (group != null && !group.isBlank()) {
                    worldGroups.put(world, group);
                }
            }
        }
        Map<String, GroupInfo> groups = new LinkedHashMap<>();
        groups.put(defaultGroup, new GroupInfo(defaultGroup, "Default", true, null));
        ConfigurationSection defs = c.getConfigurationSection("groups");
        if (defs != null) {
            for (String name : defs.getKeys(false)) {
                ConfigurationSection g = defs.getConfigurationSection(name);
                if (g == null) {
                    continue;
                }
                boolean isDefault = name.equals(defaultGroup);
                String first = g.getString("first-entry-behavior", null);
                groups.put(name, new GroupInfo(name, g.getString("display-name", name),
                        isDefault || g.getBoolean("protected", false),
                        first == null ? null : FirstEntryBehavior.parse(first)));
            }
        }
        return new Snapshot(
                c.getBoolean("enabled", false),
                c.getBoolean("panic-mode", false),
                c.getBoolean("debug", false),
                defaultGroup,
                FirstEntryBehavior.parse(c.getString("first-entry-behavior.default", "REQUIRE_ADMIN_CHOICE")),
                SeparationSettings.from(c.getConfigurationSection("separate")),
                SafetySettings.from(c.getConfigurationSection("safety")),
                WorldManagementSettings.from(c.getConfigurationSection("world-management")),
                StorageSettings.from(c.getConfigurationSection("storage")),
                Collections.unmodifiableMap(worldGroups),
                Collections.unmodifiableMap(groups));
    }

    // ----- reads (lock-free) ------------------------------------------------

    public boolean isEnabled() {
        return now.enabled();
    }

    public boolean isPanic() {
        return now.panic();
    }

    /** @return true only when switching should actually run. */
    public boolean isActive() {
        Snapshot s = now;
        return s.enabled() && !s.panic();
    }

    public boolean isDebug() {
        return now.debug();
    }

    public String defaultGroup() {
        return now.defaultGroup();
    }

    public FirstEntryBehavior firstEntryDefault() {
        return now.firstEntryDefault();
    }

    /** A group's own first-entry behaviour, or the global default. This is what arms a group. */
    public FirstEntryBehavior firstEntryFor(String group) {
        Snapshot s = now;
        GroupInfo info = s.groups().get(group);
        return info != null && info.firstEntry() != null ? info.firstEntry() : s.firstEntryDefault();
    }

    public SeparationSettings separation() {
        return now.separation();
    }

    public SafetySettings safety() {
        return now.safety();
    }

    public WorldManagementSettings worldManagement() {
        return now.worldManagement();
    }

    public StorageSettings storage() {
        return now.storage();
    }

    /** World name to group name, for every world that is mapped. */
    public Map<String, String> worldGroups() {
        return now.worldGroups();
    }

    /** Defined groups by name; always contains the default group. */
    public Map<String, GroupInfo> groups() {
        return now.groups();
    }

    /** A setting's value, or the shipped default when config.yml does not have it. */
    public synchronized boolean getBoolean(String path) {
        return config.getBoolean(path);
    }

    /** A setting's value, or the shipped default when config.yml does not have it. */
    public synchronized int getInt(String path) {
        return config.getInt(path);
    }

    // ----- writes (synchronized, persisted) ---------------------------------

    public void setEnabled(boolean value) {
        set("enabled", value);
    }

    public void setPanic(boolean value) {
        set("panic-mode", value);
    }

    public void setFirstEntryFor(String group, FirstEntryBehavior behavior) {
        set("groups." + group + ".first-entry-behavior", behavior == null ? null : behavior.name());
    }

    public void setWorldGroup(String world, String group) {
        set("world-groups." + world, group);
    }

    public void setProtectedWorlds(List<String> worlds) {
        set("world-management.protected-worlds", worlds);
    }

    /** Change one value, persist it and publish the new settings. */
    public synchronized void set(String path, Object value) {
        config.set(path, value);
        now = snapshot(config);
        if (broken != null) {
            logger.warning("Not saving config.yml: it could not be read at startup. Fix it, then run /swi reload.");
            return;
        }
        try {
            AtomicFiles.writeString(configFile.toPath(), config.saveToString());
        } catch (IOException e) {
            logger.severe("Failed to save config.yml: " + e.getMessage());
        }
    }
}
