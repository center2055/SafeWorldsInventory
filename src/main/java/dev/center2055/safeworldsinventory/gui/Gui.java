package dev.center2055.safeworldsinventory.gui;

import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.InventoryHolder;

/**
 * A SafeWorldsInventory GUI. Because each GUI is the {@link InventoryHolder} of
 * its own inventory, click routing is just an {@code instanceof} check &mdash;
 * no global open-GUI map to leak.
 */
public interface Gui extends InventoryHolder {

    /** Handle a click. The event is always cancelled before this is called. */
    void onClick(InventoryClickEvent event);

    /** Optional close hook. */
    default void onClose(InventoryCloseEvent event) {
    }
}
