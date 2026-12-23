package dev.center2055.safeworldsinventory.state;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Remembers which group the inventory a player is carrying belongs to, as a small tag on the player.
 *
 * <p>The server saves the tag in the same file and at the same moment as the inventory itself, so
 * the two always match: after a crash, after a quit on the death screen, when a world was isolated
 * or removed while the player was offline, or after the plugin was switched off for a while. The
 * world a player stands in cannot answer that question in any of those cases.
 */
public final class LiveGroup {

    private final NamespacedKey key;

    public LiveGroup(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "live-group");
    }

    /** @return the group, or null if the player was never tagged */
    public String get(Player player) {
        return player.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    public void set(Player player, String group) {
        player.getPersistentDataContainer().set(key, PersistentDataType.STRING, group);
    }
}
