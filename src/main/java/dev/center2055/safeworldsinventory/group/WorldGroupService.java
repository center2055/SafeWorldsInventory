package dev.center2055.safeworldsinventory.group;

import dev.center2055.safeworldsinventory.config.ConfigManager;
import dev.center2055.safeworldsinventory.util.Names;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Resolves which inventory group a world belongs to and manages group definitions and world
 * assignments. Everything lives in {@code config.yml}; nothing here touches saved player data.
 */
public final class WorldGroupService {

    private final ConfigManager config;

    public WorldGroupService(ConfigManager config) {
        this.config = config;
    }

    public enum CreateResult { CREATED, EXISTS, INVALID, CONFLICT }

    public enum DeleteResult { DELETED, NOT_FOUND, PROTECTED, IN_USE }

    // ----- world -> group resolution ----------------------------------------

    /** The group a world is mapped to (the default group if unmapped). */
    public String groupForWorld(String worldName) {
        return config.worldGroups().getOrDefault(worldName, config.defaultGroup());
    }

    /** @return true if the world is mapped to a non-default group. */
    public boolean isIsolated(String worldName) {
        return !groupForWorld(worldName).equals(config.defaultGroup());
    }

    // ----- group registry ---------------------------------------------------

    /** All known group names: definitions, the default, and any referenced by a world. */
    public Set<String> groupNames() {
        Set<String> names = new LinkedHashSet<>(config.groups().keySet());
        names.addAll(config.worldGroups().values());
        return names;
    }

    public GroupInfo groupInfo(String name) {
        GroupInfo info = config.groups().get(name);
        return info != null ? info : new GroupInfo(name, name, false, null);
    }

    /** Whether a group may be used under this name; explains why not. */
    public CreateResult checkName(String name) {
        if (groupNames().contains(name)) {
            return CreateResult.EXISTS;
        }
        if (!Names.isValid(name)) {
            return CreateResult.INVALID;
        }
        return Names.conflict(name, groupNames()) != null ? CreateResult.CONFLICT : CreateResult.CREATED;
    }

    /** Define a new group. */
    public CreateResult createGroup(String name) {
        if (config.groups().containsKey(name)) {
            return CreateResult.EXISTS;
        }
        CreateResult check = checkName(name);
        if (check == CreateResult.INVALID || check == CreateResult.CONFLICT) {
            return check;
        }
        config.set("groups." + name + ".display-name", name);
        config.set("groups." + name + ".protected", false);
        return CreateResult.CREATED;
    }

    /**
     * Remove a group's definition. Refuses protected groups and groups that still have worlds.
     * Never deletes any saved player data.
     */
    public DeleteResult deleteGroupDefinition(String name) {
        if (groupInfo(name).protectedGroup()) {
            return DeleteResult.PROTECTED;
        }
        if (config.worldGroups().containsValue(name)) {
            return DeleteResult.IN_USE;
        }
        if (!config.groups().containsKey(name)) {
            return DeleteResult.NOT_FOUND;
        }
        config.set("groups." + name, null);
        return DeleteResult.DELETED;
    }

    /** How many worlds are currently assigned to a group. */
    public int worldsUsingGroup(String name) {
        return (int) config.worldGroups().values().stream().filter(name::equals).count();
    }

    // ----- world assignment -------------------------------------------------

    /** Assign a world to a group, defining the group if needed. */
    public void assignWorld(String worldName, String groupName) {
        if (groupName.equals(config.defaultGroup())) {
            unassignWorld(worldName);
            return;
        }
        createGroup(groupName);
        config.setWorldGroup(worldName, groupName);
    }

    /** Return a world to the default group. Keeps all saved data. */
    public void unassignWorld(String worldName) {
        config.setWorldGroup(worldName, null);
    }

    public String defaultGroup() {
        return config.defaultGroup();
    }
}
