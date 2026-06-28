package dev.center2055.safeworldsinventory.listener;

import dev.center2055.safeworldsinventory.inventory.InventorySwitchService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/**
 * Bridges world-transition events into the {@link InventorySwitchService}.
 * Every handler short-circuits inside the service when the plugin is disabled
 * or in panic mode, so installing the plugin with default config does nothing.
 */
public final class InventorySwitchListener implements Listener {

    private final InventorySwitchService switchService;

    public InventorySwitchListener(InventorySwitchService switchService) {
        this.switchService = switchService;
    }

    /** A player moved to a different world (also covers cross-world teleports). */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        switchService.handleWorldChange(event.getPlayer());
    }

    /** A respawn may place the player into a different world/group. */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onRespawn(PlayerRespawnEvent event) {
        switchService.handleRespawn(event.getPlayer());
    }
}
