package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.command.Permissions;
import dev.center2055.safeworldsinventory.config.MessageManager;
import dev.center2055.safeworldsinventory.group.WorldGroupService;
import dev.center2055.safeworldsinventory.util.Names;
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
            info.add("&7Players inside: &f" + w.getPlayerCount());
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
                "&7Create a group named '" + ownGroup() + "'",
                "&7and isolate this world into it."));

        set(SLOT_DEFAULT, item(Material.GRASS_BLOCK, "&aReturn to default group",
                "&7Move this world back to the default group.",
                "&7Saved group data is KEPT and can be re-enabled.",
                isolated ? "" : "&8(Already in the default group.)"));

        set(SLOT_TELEPORT, item(Material.ENDER_PEARL, "&aTeleport to spawn",
                "&7Teleport yourself to this world's spawn."));

        set(SLOT_SAFETY, item(Material.WRITABLE_BOOK, "&bSafety info",
                "&7Isolating only changes config + group mapping.",
                "&7Playerdata files are never rewritten.",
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
            case SLOT_ASSIGN -> {
                if (guis.allowed(player, Permissions.ISOLATE)) {
                    guis.open(player, () -> new GroupGui(plugin, guis, 0, worldName));
                }
            }
            case SLOT_NEW_GROUP -> {
                if (guis.allowed(player, Permissions.ISOLATE)) {
                    guis.openIsolateConfirm(player, worldName, ownGroup());
                }
            }
            case SLOT_DEFAULT -> {
                if (guis.allowed(player, Permissions.ISOLATE)) {
                    revertToDefault(player);
                }
            }
            case SLOT_TELEPORT -> {
                if (guis.allowed(player, Permissions.WORLDS)) {
                    plugin.worldManagement().teleportToSpawn(player, worldName, ok -> plugin.messages().send(player,
                            ok ? "worlds.teleported" : "worlds.not-found", MessageManager.p("world", worldName)));
                }
            }
            case SLOT_DELETE -> {
                if (!plugin.worldManagement().isSupported()) {
                    plugin.messages().send(player, "deleteworld.folia");
                } else if (guis.allowed(player, Permissions.DELETE_WORLD)) {
                    guis.openDeleteConfirm(player, worldName);
                }
            }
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
                    if (guis.allowed(p, Permissions.ISOLATE)) {
                        plugin.actions().unisolate(p, worldName);
                    }
                    guis.openWorldSettings(p, worldName);
                },
                p -> guis.openWorldSettings(p, worldName));
    }

    /** The group this world is already isolated in, or a new one named after it. */
    private String ownGroup() {
        WorldGroupService groups = plugin.worldGroups();
        if (Names.isValid(worldName) && !worldName.equals(groups.defaultGroup())
                && groups.groupNames().contains(worldName)) {
            return worldName;
        }
        return Names.groupForWorld(worldName, groups.defaultGroup(), groups.groupNames());
    }
}
