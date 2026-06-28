package dev.center2055.safeworldsinventory.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.List;

/**
 * Tiny text helper. Converts '&' colour-coded strings into Adventure
 * {@link Component}s so we never touch the deprecated String messaging API.
 *
 * <p>Item names/lore are produced without the default purple italic styling
 * that Bukkit applies to custom-named items.
 */
public final class Text {

    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.legacyAmpersand();

    private Text() {
    }

    /** Parse a single '&'-coded line into a component. */
    public static Component of(String legacy) {
        if (legacy == null) {
            return Component.empty();
        }
        return LEGACY.deserialize(legacy);
    }

    /** Parse a line for use as an item name (no forced italics). */
    public static Component name(String legacy) {
        return of(legacy).decoration(TextDecoration.ITALIC, false);
    }

    /** Parse multiple '&'-coded lines into lore components (no forced italics). */
    public static List<Component> lore(List<String> lines) {
        List<Component> out = new ArrayList<>(lines.size());
        for (String line : lines) {
            out.add(of(line).decoration(TextDecoration.ITALIC, false));
        }
        return out;
    }

    /** Convenience: build lore from varargs. */
    public static List<Component> lore(String... lines) {
        return lore(List.of(lines));
    }

    /** Render a boolean as a coloured ENABLED/DISABLED tag. */
    public static String onOff(boolean value) {
        return value ? "&aENABLED" : "&cDISABLED";
    }

    /** Render a boolean as a coloured YES/NO tag. */
    public static String yesNo(boolean value) {
        return value ? "&aYES" : "&cNO";
    }
}
