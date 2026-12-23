package dev.center2055.safeworldsinventory.util;

import java.util.Collection;
import java.util.Locale;
import java.util.regex.Pattern;

/** Naming rules for inventory groups and plugin-created worlds. */
public final class Names {

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_-]{1,48}");

    private Names() {
    }

    /** Letters, digits, '_' and '-' only: safe as a file name, a YAML key and a command argument. */
    public static boolean isValid(String name) {
        return name != null && VALID.matcher(name).matches();
    }

    /** The file name a group's data is stored under. Identity for every valid name. */
    public static String fileKey(String group) {
        return group.replaceAll("[^a-zA-Z0-9_.-]", "_");
    }

    /**
     * An existing, different group whose data file would be the same as {@code name}'s, or null.
     * Compared without case because Windows and macOS file systems ignore it.
     */
    public static String conflict(String name, Collection<String> existing) {
        String key = fileKey(name).toLowerCase(Locale.ROOT);
        for (String other : existing) {
            if (!other.equals(name) && fileKey(other).toLowerCase(Locale.ROOT).equals(key)) {
                return other;
            }
        }
        return null;
    }

    /** A valid, unused group name for "isolate this world into its own group". */
    public static String groupForWorld(String world, String defaultGroup, Collection<String> existing) {
        String base = world.replaceAll("[^A-Za-z0-9_-]", "_");
        base = base.isEmpty() ? "world" : base.substring(0, Math.min(40, base.length()));
        String name = base;
        for (int i = 2; name.equalsIgnoreCase(defaultGroup) || conflict(name, existing) != null; i++) {
            name = base + "-" + i;
        }
        return name;
    }
}
