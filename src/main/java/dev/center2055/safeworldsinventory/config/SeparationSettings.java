package dev.center2055.safeworldsinventory.config;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Immutable snapshot of which player-state categories are separated per group.
 * Rebuilt whenever the config changes. Read freely from any thread.
 */
public record SeparationSettings(
        boolean inventory,
        boolean armor,
        boolean offhand,
        boolean selectedSlot,
        boolean enderChest,
        boolean xp,
        boolean health,
        boolean hunger,
        boolean saturation,
        boolean potionEffects,
        boolean gamemode,
        boolean location
) {

    public static SeparationSettings from(ConfigurationSection s) {
        if (s == null) {
            // Default: every category separated EXCEPT location (advanced/unsafe).
            return new SeparationSettings(true, true, true, true, true, true,
                    true, true, true, true, true, false);
        }
        return new SeparationSettings(
                s.getBoolean("inventory", true),
                s.getBoolean("armor", true),
                s.getBoolean("offhand", true),
                s.getBoolean("selected-slot", true),
                s.getBoolean("ender-chest", true),
                s.getBoolean("xp", true),
                s.getBoolean("health", true),
                s.getBoolean("hunger", true),
                s.getBoolean("saturation", true),
                s.getBoolean("potion-effects", true),
                s.getBoolean("gamemode", true),
                s.getBoolean("location", false)
        );
    }

    /** @return true if at least one category is separated. */
    public boolean any() {
        return inventory || armor || offhand || selectedSlot || enderChest || xp
                || health || hunger || saturation || potionEffects || gamemode || location;
    }
}
