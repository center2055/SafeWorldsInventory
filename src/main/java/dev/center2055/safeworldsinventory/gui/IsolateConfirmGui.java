package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.FirstEntryBehavior;
import dev.center2055.safeworldsinventory.config.MessageManager;
import dev.center2055.safeworldsinventory.config.SeparationSettings;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Confirmation screen shown before a world is isolated. The admin must choose a
 * first-entry behaviour (which "arms" the group) before confirming. Confirming
 * takes a safety backup, sets the world&rarr;group mapping and arms the group.
 */
public final class IsolateConfirmGui extends AbstractGui {

    private static final int SLOT_INFO = 4;
    private static final int SLOT_SEPARATED = 11;
    private static final int SLOT_FIRSTENTRY = 13;
    private static final int SLOT_BACKUP = 15;
    private static final int SLOT_CONFIRM = 29;
    private static final int SLOT_CANCEL = 33;

    private final SafeWorldsInventoryPlugin plugin;
    private final GuiManager guis;
    private final String worldName;
    private final String group;
    private final FirstEntryBehavior behavior;

    public IsolateConfirmGui(SafeWorldsInventoryPlugin plugin, GuiManager guis,
                             String worldName, String group) {
        this(plugin, guis, worldName, group, defaultBehavior(plugin, group));
    }

    public IsolateConfirmGui(SafeWorldsInventoryPlugin plugin, GuiManager guis,
                             String worldName, String group, FirstEntryBehavior behavior) {
        super("&8Isolate: " + worldName, 5);
        this.plugin = plugin;
        this.guis = guis;
        this.worldName = worldName;
        this.group = group;
        this.behavior = behavior;
        render();
    }

    private static FirstEntryBehavior defaultBehavior(SafeWorldsInventoryPlugin plugin, String group) {
        FirstEntryBehavior b = plugin.configManager().firstEntryFor(group);
        // Pre-select a concrete (armed) choice so the admin can confirm directly.
        return b == FirstEntryBehavior.REQUIRE_ADMIN_CHOICE ? FirstEntryBehavior.CLONE_CURRENT : b;
    }

    private void render() {
        set(SLOT_INFO, item(Material.MAP, "&eIsolate '" + worldName + "'",
                "&7Target group: &b" + group,
                "&7No vanilla playerdata is touched.",
                "&7Saved data is kept if you later revert.",
                plugin.configManager().isEnabled()
                        ? "&7Plugin is &aENABLED&7."
                        : "&cPlugin is DISABLED; enable it for switching to take effect."));

        set(SLOT_SEPARATED, item(Material.CHEST, "&aWhat will be separated", separatedLore()));

        boolean armed = behavior != FirstEntryBehavior.REQUIRE_ADMIN_CHOICE;
        set(SLOT_FIRSTENTRY, item(armed ? Material.LIME_DYE : Material.GRAY_DYE,
                "&aFirst-entry behaviour: &f" + behavior.name(),
                "&7EMPTY &8- start the group empty",
                "&7CLONE_CURRENT &8- copy current inventory in",
                "&7REQUIRE_ADMIN_CHOICE &8- do not arm yet",
                "",
                armed ? "&aThis choice arms the group." : "&eGroup will NOT switch until armed.",
                "&eClick to cycle."));

        set(SLOT_BACKUP, item(Material.ENDER_CHEST, "&aSafety backup",
                backupEnabled()
                        ? "&aA full backup will be taken on confirm."
                        : "&7Backups before changes are disabled in config."));

        set(SLOT_CONFIRM, item(Material.GREEN_WOOL, "&a&lCONFIRM ISOLATION",
                "&7Isolate '" + worldName + "' into '" + group + "'.",
                armed ? "&aSwitching will be active." : "&eGroup stays inert until armed."));
        set(SLOT_CANCEL, item(Material.RED_WOOL, "&c&lCANCEL", "&7Nothing happens."));
        fillEmpty();
    }

    private boolean backupEnabled() {
        return plugin.configManager().safety().backupBeforeGroupChange()
                || plugin.configManager().safety().backupBeforeEnable();
    }

    private List<String> separatedLore() {
        SeparationSettings s = plugin.configManager().separation();
        List<String> lore = new ArrayList<>();
        addLine(lore, "Inventory", s.inventory());
        addLine(lore, "Armor", s.armor());
        addLine(lore, "Offhand", s.offhand());
        addLine(lore, "Selected slot", s.selectedSlot());
        addLine(lore, "Ender chest", s.enderChest());
        addLine(lore, "XP", s.xp());
        addLine(lore, "Health", s.health());
        addLine(lore, "Hunger", s.hunger());
        addLine(lore, "Saturation", s.saturation());
        addLine(lore, "Potion effects", s.potionEffects());
        addLine(lore, "Gamemode", s.gamemode());
        addLine(lore, "Location", s.location());
        return lore;
    }

    private void addLine(List<String> lore, String label, boolean on) {
        lore.add((on ? "&a+ " : "&8- ") + "&7" + label);
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        switch (event.getSlot()) {
            case SLOT_FIRSTENTRY -> guis.open(player,
                    new IsolateConfirmGui(plugin, guis, worldName, group, behavior.next()));
            case SLOT_CONFIRM -> confirm(player);
            case SLOT_CANCEL -> guis.openWorldSettings(player, worldName);
            default -> {
                // info items
            }
        }
    }

    private void confirm(Player player) {
        plugin.platform().scheduler().runAsync(() -> {
            if (backupEnabled()) {
                try {
                    Path path = plugin.backups().createFullBackup();
                    plugin.messages().send(player, "backup.before-enable",
                            MessageManager.p("path", path.toString()));
                } catch (Exception e) {
                    plugin.messages().send(player, "backup.failed",
                            MessageManager.p("error", String.valueOf(e.getMessage())));
                    return; // do not change mapping if the safety backup failed
                }
            }
            // Arm the group, then map the world to it.
            plugin.configManager().setFirstEntryFor(group, behavior);
            plugin.worldGroups().assignWorld(worldName, group);
            plugin.messages().send(player, "isolate.done",
                    MessageManager.p("world", worldName, "group", group));
            if (behavior == FirstEntryBehavior.REQUIRE_ADMIN_CHOICE) {
                plugin.messages().send(player, "isolate.require-admin-choice",
                        MessageManager.p("group", group));
            }
            guis.openWorldSettings(player, worldName);
        });
    }
}
