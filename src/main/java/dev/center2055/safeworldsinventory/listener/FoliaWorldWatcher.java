package dev.center2055.safeworldsinventory.listener;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.inventory.InventorySwitchService;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Notices world changes and respawns on Folia, which never fires {@code PlayerChangedWorldEvent} or
 * {@code PlayerPostRespawnEvent}. Every player gets a small task on their own region thread that
 * compares the current world with the one from the tick before.
 */
public final class FoliaWorldWatcher implements Listener {

    private final SafeWorldsInventoryPlugin plugin;
    private final InventorySwitchService switchService;

    public FoliaWorldWatcher(SafeWorldsInventoryPlugin plugin, InventorySwitchService switchService) {
        this.plugin = plugin;
        this.switchService = switchService;
        Bukkit.getOnlinePlayers().forEach(this::watch);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        watch(event.getPlayer());
    }

    private void watch(Player player) {
        Watch watch = new Watch(player);
        player.getScheduler().runAtFixedRate(plugin, task -> watch.tick(), null, 1L, 1L);
    }

    private final class Watch {

        private final Player player;
        private World world;
        private boolean dead;

        Watch(Player player) {
            this.player = player;
        }

        void tick() {
            if (player.isDead()) {
                dead = true;
                switchService.rememberDeparture(player, null); // do not send them back to where they died
                return;
            }
            World current = player.getWorld();
            if (dead || current != world) {
                dead = false;
                world = current;
                switchService.sync(player);
            } else {
                switchService.rememberDeparture(player, player.getLocation());
            }
        }
    }
}
