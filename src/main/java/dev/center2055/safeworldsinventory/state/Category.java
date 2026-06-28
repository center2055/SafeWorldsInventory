package dev.center2055.safeworldsinventory.state;

import dev.center2055.safeworldsinventory.config.SeparationSettings;

/** The individually-toggleable categories of player state. */
public enum Category {
    INVENTORY,
    ARMOR,
    OFFHAND,
    SELECTED_SLOT,
    ENDER_CHEST,
    XP,
    HEALTH,
    HUNGER,
    SATURATION,
    POTION_EFFECTS,
    GAMEMODE,
    LOCATION;

    /** Whether this category is separated according to the given settings. */
    public boolean enabledIn(SeparationSettings s) {
        return switch (this) {
            case INVENTORY -> s.inventory();
            case ARMOR -> s.armor();
            case OFFHAND -> s.offhand();
            case SELECTED_SLOT -> s.selectedSlot();
            case ENDER_CHEST -> s.enderChest();
            case XP -> s.xp();
            case HEALTH -> s.health();
            case HUNGER -> s.hunger();
            case SATURATION -> s.saturation();
            case POTION_EFFECTS -> s.potionEffects();
            case GAMEMODE -> s.gamemode();
            case LOCATION -> s.location();
        };
    }
}
