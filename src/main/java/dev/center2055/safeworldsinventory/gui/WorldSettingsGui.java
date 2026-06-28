package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.MessageManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

/** Per-world actions: isolate, revert, create group, teleport, delete. */
public final class WorldSettingsGui extends AbstractGui {

    private static final int SLOT_INFO = 4;
    private static final int SLOT_ASSIGN = 10;
    private static final int SLOT_NEW_GROUP = 12;
    private static final int SLOT_DEFAULT = 14;
    private static final int SLOT_TELEPORT = 16;
    private static final int SLOT_SAFETY = 21;
    private static final int SLOT_DELETE = 23;
    private static final int SLOT_BACK = 26;

    private final SafeWorldsInventoryPlugin plugin;
    private final GuiManager guis;
    private final String worldName;

    public WorldSettingsGui(SafeWorldsInventoryPlugin plugin, GuiManager guis, String worldName) {
        super("&8World: " + worldName, 3);
        this.plugin = plugin;
        this.guis = guis;
        this.worldName = worldName;
        render();
    }

    private void render() {
        World w = Bukkit.getWorld(worldName);
        String mapped = plugin.worldGroups().groupForWorld(worldName);
        boolean isolated = plugin.worldGroups().isIsolated(worldName);

        List<String> info = new ArrayList<>();
        if (w != null) {
            info.add("&7Environment: &f" + w.getEnvironment().name());
            info.add("&7Players inside: &f" + w.getPlayers().size());
        } else {
            info.add("&cWorld not currently loaded.");
        }
        info.add("&7Current group: &b" + mapped);
        info.add("&7Isolated: " + (isolated ? "&aYES" : "&cNO"));
        set(SLOT_INFO, item(Material.MAP, "&a" + worldName, info));

        set(SLOT_ASSIGN, item(Material.CHEST, "&aAssign to a group",
                "&7Pick an existing inventory group",
                "&7for this world (with confirmation)."));

        set(SLOT_NEW_GROUP, item(Material.ANVIL, "&aIsolate into its own group",
                "&7Create a group named '" + worldName + "'",
                "&7and isolate this world into it."));

        set(SLOT_DEFAULT, item(Material.GRASS_BLOCK, "&aReturn to default group",
                "&7Move this world back to the default group.",
                "&7Saved group data is KEPT and can be re-enabled.",
                isolated ? "" : "&8(Already in the default group.)"));

        set(SLOT_TELEPORT, item(Material.ENDER_PEARL, "&aTeleport to spawn",
                "&7Teleport yourself to this world's spawn."));

        set(SLOT_SAFETY, item(Material.WRITABLE_BOOK, "&bSafety info",
                "&7Isolating only changes config + group mapping.",
                "&7Vanilla playerdata is never touched.",
                "&7Reverting keeps all saved inventory data."));

        set(SLOT_DELETE, item(Material.TNT, "&c&lDelete world",
                "&7Permanently delete this world's folder.",
                "&7Inventory/group data is always preserved.",
                "&7Strong confirmation is required."));

        set(SLOT_BACK, item(Material.ARROW, "&7Back", "&7Return to the world list."));
        fillEmpty();
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        switch (event.getSlot()) {
            case SLOT_ASSIGN -> guis.open(player, new GroupGui(plugin, guis, 0, worldName));
            case SLOT_NEW_GROUP -> {
                plugin.worldGroups().createGroup(worldName, worldName);
                guis.openIsolateConfirm(player, worldName, worldName);
            }
            case SLOT_DEFAULT -> revertToDefault(player);
            case SLOT_TELEPORT -> teleport(player);
            case SLOT_DELETE -> guis.openDeleteConfirm(player, worldName);
            case SLOT_BACK -> guis.openWorldList(player, 0);
            default -> {
                // info / safety / filler
            }
        }
    }

    private void revertToDefault(Player player) {
        if (!plugin.worldGroups().isIsolated(worldName)) {
            plugin.messages().send(player, "isolate.not-isolated",
                    MessageManager.p("world", worldName));
            return;
        }
        List<String> info = new ArrayList<>();
        info.add("&7Return '" + worldName + "' to the default group.");
        info.add("&aSaved group data is KEPT (not deleted).");
        info.add("&7You can re-isolate later to restore it.");
        guis.openConfirm(player, "&2Revert isolation?", info,
                p -> {
                    plugin.worldGroups().unassignWorld(worldName);
                    plugin.messages().send(p, "isolate.reverted",
                            MessageManager.p("world", worldName));
                    guis.openWorldSettings(p, worldName);
                },
                p -> guis.openWorldSettings(p, worldName));
    }

    private void teleport(Player player) {
        if (plugin.worldManagement().teleportToSpawn(player, worldName)) {
            plugin.messages().send(player, "worlds.teleported",
                    MessageManager.p("world", worldName));
        } else {
            plugin.messages().send(player, "worlds.not-found",
                    MessageManager.p("world", worldName));
        }
    }
}
