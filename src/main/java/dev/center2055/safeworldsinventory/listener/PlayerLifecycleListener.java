package dev.center2055.safeworldsinventory.listener;

import dev.center2055.safeworldsinventory.inventory.InventorySwitchService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Handles join/quit. On join we (safely) load isolated-group data; on quit we
 * save the player's current group. Both are no-ops while the plugin is disabled
 * or in panic mode.
 */
public final class PlayerLifecycleListener implements Listener {

    private final InventorySwitchService switchService;

    public PlayerLifecycleListener(InventorySwitchService switchService) {
        this.switchService = switchService;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        switchService.handleJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        // Quit events run on the player's owning thread while the player is still
        // valid, so the service captures synchronously here.
        switchService.handleQuit(event.getPlayer());
    }
}
