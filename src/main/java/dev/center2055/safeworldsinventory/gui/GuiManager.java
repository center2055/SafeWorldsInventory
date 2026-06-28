package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;

import java.util.function.Consumer;

/**
 * Opens GUIs on the correct thread and routes inventory events to the owning
 * {@link Gui}. All SWI GUIs are read-only menus, so every click/drag is
 * cancelled before any handler runs &mdash; players can never pull items out.
 */
public final class GuiManager implements Listener {

    private final SafeWorldsInventoryPlugin plugin;

    public GuiManager(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
    }

    public SafeWorldsInventoryPlugin plugin() {
        return plugin;
    }

    // ----- opening ----------------------------------------------------------

    public void open(Player player, Gui gui) {
        // Deferred by a tick so re-opening from inside a click event never opens
        // an inventory during event processing (which can desync the client).
        plugin.platform().scheduler().runAtEntityLater(player,
                () -> {
                    if (player.isOnline()) {
                        player.openInventory(gui.getInventory());
                    }
                },
                () -> {
                }, 1L);
    }

    public void openMain(Player player) {
        open(player, new MainGui(plugin, this));
    }

    public void openWorldList(Player player, int page) {
        open(player, new WorldListGui(plugin, this, page));
    }

    public void openWorldSettings(Player player, String worldName) {
        open(player, new WorldSettingsGui(plugin, this, worldName));
    }

    public void openGroups(Player player, int page) {
        open(player, new GroupGui(plugin, this, page));
    }

    public void openCreateWorld(Player player) {
        open(player, new CreateWorldGui(plugin, this));
    }

    public void openSettingsRoot(Player player) {
        open(player, new SettingsGui(plugin, this, null));
    }

    public void openSettingsCategory(Player player, SettingsGui.Category category) {
        open(player, new SettingsGui(plugin, this, category));
    }

    public void openDeleteConfirm(Player player, String worldName) {
        open(player, new DeleteWorldConfirmGui(plugin, this, worldName));
    }

    public void openIsolateConfirm(Player player, String worldName, String group) {
        open(player, new IsolateConfirmGui(plugin, this, worldName, group));
    }

    /** A generic yes/no confirmation screen. */
    public void openConfirm(Player player, String legacyTitle, java.util.List<String> info,
                            Consumer<Player> onConfirm, Consumer<Player> onCancel) {
        open(player, new ConfirmGui(this, legacyTitle, info, onConfirm, onCancel));
    }

    // ----- event routing ----------------------------------------------------

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof Gui gui) {
            // Read-only menu: cancel everything, including shift-clicks and
            // number-key swaps from the player's own inventory.
            event.setCancelled(true);
            if (event.getClickedInventory() != null
                    && event.getClickedInventory().getHolder() instanceof Gui
                    && event.getWhoClicked() instanceof Player) {
                try {
                    gui.onClick(event);
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("GUI click handler error: " + e);
                }
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Gui) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Gui gui) {
            try {
                gui.onClose(event);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("GUI close handler error: " + e);
            }
        }
    }
}
