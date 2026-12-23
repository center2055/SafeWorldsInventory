package dev.center2055.safeworldsinventory.group;

import dev.center2055.safeworldsinventory.config.FirstEntryBehavior;

/**
 * One entry of the {@code groups:} config section.
 *
 * @param firstEntry this group's own first-entry behaviour, or null to use the global default
 */
public record GroupInfo(String name, String displayName, boolean protectedGroup, FirstEntryBehavior firstEntry) {
}
