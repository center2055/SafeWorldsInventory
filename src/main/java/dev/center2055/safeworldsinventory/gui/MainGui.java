package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.MessageManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The root admin menu. */
public final class MainGui extends AbstractGui {

    private final SafeWorldsInventoryPlugin plugin;
    private final GuiManager guis;

    private static final int SLOT_STATUS = 4;
    private static final int SLOT_TOGGLE = 19;
    private static final int SLOT_WORLDS = 21;
    private static final int SLOT_GROUPS = 23;
    private static final int SLOT_SETTINGS = 25;
    private static final int SLOT_CREATE = 30;
    private static final int SLOT_BACKUP = 31;
    private static final int SLOT_PANIC = 32;
    private static final int SLOT_INFO = 49;

    public MainGui(SafeWorldsInventoryPlugin plugin, GuiManager guis) {
        super("&8SafeWorldsInventory", 6);
        this.plugin = plugin;
        this.guis = guis;
        render();
    }

    private void render() {
        boolean enabled = plugin.configManager().isEnabled();
        boolean panic = plugin.configManager().isPanic();
        int worldCount = Bukkit.getWorlds().size();
        int isolated = countIsolatedLoaded();
        int groupCount = plugin.worldGroups().groupNames().size();

        set(SLOT_STATUS, item(Material.BOOK, "&bSafeWorldsInventory &7status",
                "&7Enabled: " + (enabled ? "&aYES" : "&cNO"),
                "&7Panic mode: " + (panic ? "&4YES" : "&aNO"),
                "&7Platform: &f" + plugin.platform().platformName(),
                "&7Loaded worlds: &f" + worldCount,
                "&7Isolated worlds: &f" + isolated,
                "&7Groups: &f" + groupCount,
                "&7Default group: &f" + plugin.worldGroups().defaultGroup()));

        if (enabled) {
            set(SLOT_TOGGLE, item(Material.LIME_DYE, "&aSeparation: ENABLED",
                    "&7Inventory switching is active.",
                    "&7(Panic mode and per-group arming still apply.)",
                    "",
                    "&eClick to DISABLE (makes the plugin passive)."));
        } else {
            set(SLOT_TOGGLE, item(Material.GRAY_DYE, "&cSeparation: DISABLED",
                    "&7The plugin is completely passive.",
                    "&7Nothing is changed until you enable it.",
                    "",
                    "&eClick to ENABLE (a safety backup is taken first)."));
        }

        set(SLOT_WORLDS, item(Material.GRASS_BLOCK, "&aWorlds",
                "&7View every loaded world and its",
                "&7inventory group. Isolate or revert worlds.",
                "",
                "&eClick to open."));

        set(SLOT_GROUPS, item(Material.CHEST, "&aInventory groups",
                "&7Create and manage groups.",
                "&7Deleting a group never deletes player data.",
                "",
                "&eClick to open."));

        set(SLOT_SETTINGS, item(Material.COMPARATOR, "&aSettings",
                "&7Manage every config option in-game:",
                "&7separated data, safety, first-entry,",
                "&7world management, storage & debug.",
                "",
                "&eClick to open."));

        set(SLOT_CREATE, item(Material.FILLED_MAP, "&aCreate world",
                "&7Create a new world from a preset.",
                "&7New worlds are NEVER isolated automatically.",
                "",
                "&eClick to open."));

        set(SLOT_BACKUP, item(Material.ENDER_CHEST, "&aFull backup",
                "&7Create a timestamped backup of all",
                "&7plugin data (config + saved inventories).",
                "",
                "&eClick to back up now."));

        if (panic) {
            set(SLOT_PANIC, item(Material.REDSTONE_BLOCK, "&4PANIC MODE: ON",
                    "&7All inventory switching is suspended.",
                    "&7No data has been deleted.",
                    "",
                    "&eClick to turn panic OFF."));
        } else {
            set(SLOT_PANIC, item(Material.REDSTONE, "&cPanic mode: off",
                    "&7Instantly suspend all switching",
                    "&7without deleting any data.",
                    "",
                    "&eClick to turn panic ON."));
        }

        set(SLOT_INFO, item(Material.WRITABLE_BOOK, "&bSafety model",
                "&7- Vanilla playerdata is never edited.",
                "&7- Saved inventories are never auto-deleted.",
                "&7- All writes are atomic with rolling backups.",
                "&7- Errors fail closed: your items are kept.",
                "&7- Reverting isolation keeps saved data."));

        fillEmpty();
    }

    private int countIsolatedLoaded() {
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            if (!plugin.switchService().resolveGroup(w.getName())
                    .equals(plugin.worldGroups().defaultGroup())) {
                n++;
            }
        }
        return n;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        switch (event.getSlot()) {
            case SLOT_TOGGLE -> toggleEnabled(player);
            case SLOT_WORLDS -> guis.openWorldList(player, 0);
            case SLOT_GROUPS -> guis.openGroups(player, 0);
            case SLOT_SETTINGS -> guis.openSettingsRoot(player);
            case SLOT_CREATE -> guis.openCreateWorld(player);
            case SLOT_BACKUP -> doBackup(player);
            case SLOT_PANIC -> togglePanic(player);
            default -> {
                // status/info/filler: no action
            }
        }
    }

    private void toggleEnabled(Player player) {
        if (plugin.configManager().isEnabled()) {
            plugin.configManager().setEnabled(false);
            plugin.messages().send(player, "general.disabled-now");
            guis.openMain(player);
            return;
        }
        List<String> info = new ArrayList<>();
        info.add("&7You are about to ENABLE inventory separation.");
        info.add("&7Nothing changes until a world is isolated AND armed.");
        if (plugin.configManager().safety().backupBeforeEnable()) {
            info.add("&aA full safety backup will be taken first.");
        }
        info.add("&7Vanilla playerdata is never touched.");
        guis.openConfirm(player, "&2Enable separation?", info,
                p -> enableWithBackup(p),
                p -> guis.openMain(p));
    }

    private void enableWithBackup(Player player) {
        plugin.platform().scheduler().runAsync(() -> {
            if (plugin.configManager().safety().backupBeforeEnable()) {
                try {
                    Path path = plugin.backups().createFullBackup();
                    plugin.messages().send(player, "backup.before-enable",
                            MessageManager.p("path", path.toString()));
                } catch (Exception e) {
                    plugin.messages().send(player, "backup.failed",
                            MessageManager.p("error", String.valueOf(e.getMessage())));
                    // Do not enable if the requested safety backup failed.
                    return;
                }
            }
            plugin.configManager().setEnabled(true);
            // Baseline tracking for everyone already online so the first world
            // change after enabling saves to the right group.
            plugin.switchService().initTrackingForOnline();
            plugin.messages().send(player, "general.enabled-now");
            guis.openMain(player);
        });
    }

    private void togglePanic(Player player) {
        boolean now = !plugin.configManager().isPanic();
        plugin.configManager().setPanic(now);
        if (!now) {
            // Resuming: re-baseline tracking from players' current worlds.
            plugin.switchService().initTrackingForOnline();
        }
        plugin.messages().send(player, now ? "panic.enabled" : "panic.disabled");
        guis.openMain(player);
    }

    private void doBackup(Player player) {
        plugin.messages().send(player, "backup.starting");
        plugin.platform().scheduler().runAsync(() -> {
            try {
                Path path = plugin.backups().createFullBackup();
                plugin.messages().send(player, "backup.done",
                        MessageManager.p("path", path.toString()));
            } catch (Exception e) {
                plugin.messages().send(player, "backup.failed",
                        MessageManager.p("error", String.valueOf(e.getMessage())));
            }
        });
    }
}
