package dev.center2055.safeworldsinventory.config;

import org.bukkit.configuration.ConfigurationSection;

/** Immutable snapshot of the {@code storage:} config section. */
public record StorageSettings(
        String type,
        boolean autosaveOnQuit,
        boolean saveOnPluginDisable
) {

    public static StorageSettings from(ConfigurationSection s) {
        if (s == null) {
            return new StorageSettings("yaml", true, true);
        }
        return new StorageSettings(
                s.getString("type", "yaml"),
                s.getBoolean("autosave-on-quit", true),
                s.getBoolean("save-on-plugin-disable", true)
        );
    }
}
