package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.MessageManager;
import dev.center2055.safeworldsinventory.world.WorldManagementService;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

/** Strong confirmation before deleting a world folder. */
public final class DeleteWorldConfirmGui extends AbstractGui {

    private static final int SLOT_INFO = 13;
    private static final int SLOT_CONFIRM = 29;
    private static final int SLOT_CANCEL = 33;

    private final SafeWorldsInventoryPlugin plugin;
    private final GuiManager guis;
    private final String worldName;

    public DeleteWorldConfirmGui(SafeWorldsInventoryPlugin plugin, GuiManager guis, String worldName) {
        super("&4Delete world: " + worldName, 5);
        this.plugin = plugin;
        this.guis = guis;
        this.worldName = worldName;
        render();
    }

    private void render() {
        World w = Bukkit.getWorld(worldName);
        List<String> info = new ArrayList<>();
        info.add("&c&lThis permanently deletes the world folder.");
        info.add("&7World: &f" + worldName);
        if (w != null) {
            info.add("&7Players inside: &f" + w.getPlayers().size());
        } else {
            info.add("&cWorld is not loaded.");
        }
        info.add("");
        info.add("&aInventory & group data is ALWAYS preserved.");
        info.add("&7Protected/default worlds cannot be deleted.");
        info.add("&7A plugin-data backup is taken first (if enabled).");
        set(SLOT_INFO, item(Material.TNT, "&c&lConfirm deletion of '" + worldName + "'", info));

        set(SLOT_CONFIRM, item(Material.RED_WOOL, "&4&lSHIFT-CLICK TO DELETE",
                "&7Shift-click required to prevent misclicks.",
                "&cThis cannot be undone."));
        set(SLOT_CANCEL, item(Material.GREEN_WOOL, "&a&lCANCEL (keep world)",
                "&7Nothing happens."));
        fillEmpty();
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        if (event.getSlot() == SLOT_CANCEL) {
            guis.openWorldSettings(player, worldName);
            return;
        }
        if (event.getSlot() == SLOT_CONFIRM) {
            if (!event.getClick().isShiftClick()) {
                plugin.messages().send(player, "deleteworld.confirm-prompt",
                        MessageManager.p("world", worldName));
                return;
            }
            doDelete(player);
        }
    }

    private void doDelete(Player player) {
        plugin.messages().send(player, "deleteworld.deleting", MessageManager.p("world", worldName));
        plugin.worldManagement().deleteWorld(worldName, outcome -> {
            switch (outcome.result()) {
                case OK -> plugin.messages().send(player, "deleteworld.deleted",
                        MessageManager.p("world", worldName));
                case PROTECTED -> plugin.messages().send(player, "deleteworld.protected",
                        MessageManager.p("world", worldName));
                case DEFAULT_WORLD -> plugin.messages().send(player, "deleteworld.default-world",
                        MessageManager.p("world", worldName));
                case PLAYERS_INSIDE -> plugin.messages().send(player, "deleteworld.players-inside",
                        MessageManager.p("world", worldName, "count", outcome.detail()));
                case NOT_LOADED -> plugin.messages().send(player, "deleteworld.not-loaded",
                        MessageManager.p("world", worldName));
                case DISABLED -> plugin.messages().send(player, "deleteworld.disabled");
                case FOLIA_UNSUPPORTED, UNLOAD_FAILED, DELETE_FAILED -> plugin.messages().send(player,
                        "deleteworld.failed", MessageManager.p("error",
                                outcome.result() + " " + outcome.detail()));
            }
            guis.openWorldList(player, 0);
        });
    }
}
