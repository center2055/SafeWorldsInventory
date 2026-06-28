package dev.center2055.safeworldsinventory.group;

import dev.center2055.safeworldsinventory.config.ConfigManager;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Resolves which inventory group a world belongs to and manages group
 * definitions and world&rarr;group assignments.
 *
 * <p>All state is stored in {@code config.yml} via {@link ConfigManager}:
 * <ul>
 *   <li>{@code groups:} &mdash; group definitions (display name, protected flag)</li>
 *   <li>{@code world-groups:} &mdash; the world &rarr; group mapping</li>
 * </ul>
 * Keeping both in one file means {@code /swi reload} re-reads everything
 * consistently, and reverting isolation only ever edits this mapping &mdash;
 * never any saved player data.
 */
public final class WorldGroupService {

    private final ConfigManager config;

    public WorldGroupService(ConfigManager config) {
        this.config = config;
    }

    /** Outcome of attempting to delete a group's mapping/definition. */
    public enum DeleteResult {
        DELETED,
        NOT_FOUND,
        PROTECTED,
        IN_USE
    }

    // ----- world -> group resolution --------------------------------------

    /** The group a world belongs to ({@link ConfigManager#defaultGroup()} if unmapped). */
    public String groupForWorld(String worldName) {
        return config.worldGroups().getOrDefault(worldName, config.defaultGroup());
    }

    /** @return true if the world is mapped to a non-default group. */
    public boolean isIsolated(String worldName) {
        return !groupForWorld(worldName).equals(config.defaultGroup());
    }

    // ----- group registry --------------------------------------------------

    /** All known group names: definitions + default + any referenced by a world. */
    public Set<String> groupNames() {
        Set<String> names = new LinkedHashSet<>();
        names.add(config.defaultGroup());
        ConfigurationSection groups = config.rawSection("groups");
        if (groups != null) {
            names.addAll(groups.getKeys(false));
        }
        names.addAll(config.worldGroups().values());
        return names;
    }

    public boolean groupExists(String name) {
        return groupNames().contains(name);
    }

    public GroupInfo groupInfo(String name) {
        boolean isDefault = name.equals(config.defaultGroup());
        ConfigurationSection groups = config.rawSection("groups");
        String display = name;
        boolean prot = isDefault;
        if (groups != null && groups.isConfigurationSection(name)) {
            ConfigurationSection g = groups.getConfigurationSection(name);
            display = g.getString("display-name", name);
            prot = g.getBoolean("protected", isDefault);
        } else if (isDefault) {
            display = "Default";
        }
        return new GroupInfo(name, display, prot);
    }

    public boolean isProtected(String name) {
        return groupInfo(name).protectedGroup();
    }

    /** Create a group definition if absent. */
    public boolean createGroup(String name, String displayName) {
        if (groupExists(name) && config.rawSection("groups") != null
                && config.rawSection("groups").isConfigurationSection(name)) {
            return false;
        }
        config.set("groups." + name + ".display-name",
                displayName != null && !displayName.isBlank() ? displayName : name);
        config.set("groups." + name + ".protected", false);
        return true;
    }

    /**
     * Remove a group's definition. Refuses protected groups and groups still
     * assigned to one or more worlds. Never deletes any saved player data.
     */
    public DeleteResult deleteGroupDefinition(String name) {
        if (name.equals(config.defaultGroup()) || isProtected(name)) {
            return DeleteResult.PROTECTED;
        }
        ConfigurationSection groups = config.rawSection("groups");
        boolean defined = groups != null && groups.isConfigurationSection(name);
        boolean referenced = config.worldGroups().containsValue(name);
        if (referenced) {
            return DeleteResult.IN_USE;
        }
        if (!defined) {
            return DeleteResult.NOT_FOUND;
        }
        config.set("groups." + name, null);
        return DeleteResult.DELETED;
    }

    /** How many worlds are currently assigned to a group. */
    public int worldsUsingGroup(String name) {
        int count = 0;
        for (String g : config.worldGroups().values()) {
            if (g.equals(name)) {
                count++;
            }
        }
        return count;
    }

    // ----- world assignment -------------------------------------------------

    /** Assign a world to a group, creating the group definition if needed. */
    public void assignWorld(String worldName, String groupName) {
        if (groupName.equals(config.defaultGroup())) {
            unassignWorld(worldName);
            return;
        }
        if (config.rawSection("groups") == null
                || !config.rawSection("groups").isConfigurationSection(groupName)) {
            createGroup(groupName, groupName);
        }
        config.setWorldGroup(worldName, groupName);
    }

    /** Return a world to the default group (removes its mapping). Keeps data. */
    public void unassignWorld(String worldName) {
        config.removeWorldGroup(worldName);
    }

    public Map<String, String> worldGroups() {
        return config.worldGroups();
    }

    public String defaultGroup() {
        return config.defaultGroup();
    }
}
