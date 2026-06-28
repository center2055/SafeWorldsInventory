package dev.center2055.safeworldsinventory.config;

/**
 * What happens the first time a player enters an isolated group for which they
 * have no saved data yet.
 */
public enum FirstEntryBehavior {

    /** Start the group empty (clear the separated categories). */
    EMPTY,

    /** Copy the player's current state into the new group, changing nothing live. */
    CLONE_CURRENT,

    /**
     * Do not activate isolation until an admin explicitly chooses EMPTY or
     * CLONE_CURRENT in the GUI. At runtime this behaves conservatively: the
     * player's current inventory is left untouched and nothing is persisted.
     */
    REQUIRE_ADMIN_CHOICE;

    /** Parse leniently; unknown/blank values fall back to the safest option. */
    public static FirstEntryBehavior parse(String raw) {
        if (raw == null) {
            return REQUIRE_ADMIN_CHOICE;
        }
        try {
            return valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return REQUIRE_ADMIN_CHOICE;
        }
    }

    /** Cycle to the next behaviour (used by the Settings GUI). */
    public FirstEntryBehavior next() {
        return switch (this) {
            case EMPTY -> CLONE_CURRENT;
            case CLONE_CURRENT -> REQUIRE_ADMIN_CHOICE;
            case REQUIRE_ADMIN_CHOICE -> EMPTY;
        };
    }
}
