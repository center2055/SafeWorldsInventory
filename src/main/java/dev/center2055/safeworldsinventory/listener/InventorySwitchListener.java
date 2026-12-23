package dev.center2055.safeworldsinventory.listener;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import dev.center2055.safeworldsinventory.inventory.InventorySwitchService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Feeds player events into the {@link InventorySwitchService}. Switching runs at LOWEST priority so
 * that plugins which hand out items on join or world change add them to the right inventory.
 *
 * <p>Folia fires neither the world-change nor the respawn event; {@link FoliaWorldWatcher} covers it.
 */
public final class InventorySwitchListener implements Listener {

    private final InventorySwitchService switchService;

    public InventorySwitchListener(InventorySwitchService switchService) {
        this.switchService = switchService;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        switchService.sync(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        switchService.sync(event.getPlayer());
    }

    /** Covers respawning in the same world after a quit on the death screen. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onRespawn(PlayerPostRespawnEvent event) {
        switchService.sync(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        switchService.handleQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        rememberDeparture(event);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        rememberDeparture(event);
    }

    private void rememberDeparture(PlayerTeleportEvent event) {
        if (event.getTo() != null && event.getTo().getWorld() != event.getFrom().getWorld()) {
            switchService.rememberDeparture(event.getPlayer(), event.getFrom());
        }
    }
}
