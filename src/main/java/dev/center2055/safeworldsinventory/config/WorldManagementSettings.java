package dev.center2055.safeworldsinventory.config;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/** Immutable snapshot of the {@code world-management:} config section. */
public record WorldManagementSettings(
        boolean allowWorldCreate,
        boolean allowWorldDelete,
        boolean unloadWorldBeforeDelete,
        boolean refuseDeleteIfPlayersInside,
        boolean refuseDeleteDefaultWorlds,
        List<String> protectedWorlds
) {

    public static WorldManagementSettings from(ConfigurationSection s) {
        if (s == null) {
            return new WorldManagementSettings(true, true, true, true, true,
                    List.of("world", "world_nether", "world_the_end"));
        }
        return new WorldManagementSettings(
                s.getBoolean("allow-world-create", true),
                s.getBoolean("allow-world-delete", true),
                s.getBoolean("unload-world-before-delete", true),
                s.getBoolean("refuse-delete-if-players-inside", true),
                s.getBoolean("refuse-delete-default-worlds", true),
                List.copyOf(s.getStringList("protected-worlds"))
        );
    }

    public boolean isProtected(String worldName) {
        return protectedWorlds.stream().anyMatch(w -> w.equalsIgnoreCase(worldName));
    }
}
