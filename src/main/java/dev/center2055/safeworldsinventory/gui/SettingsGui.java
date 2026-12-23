package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.command.Permissions;
import dev.center2055.safeworldsinventory.config.ConfigManager;
import dev.center2055.safeworldsinventory.config.FirstEntryBehavior;
import dev.center2055.safeworldsinventory.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Edit every {@code config.yml} option in-game. The root view lists categories;
 * each category renders one item per setting:
 * <ul>
 *   <li>left-click toggles a boolean / cycles an enum / increments a number</li>
 *   <li>right-click prints a detailed explanation in chat</li>
 *   <li>shift-click adjusts numbers in larger steps</li>
 * </ul>
 * Changes update the runtime config immediately, persist to disk, and never
 * trigger any inventory migration or deletion. Lowering a safety setting below
 * its default warns the admin. Changing a separation toggle while isolation is
 * active requires confirmation.
 */
public final class SettingsGui extends AbstractGui {

    public enum Category {
        SEPARATED("Separated Data", Material.CHEST),
        SAFETY("Safety", Material.SHIELD),
        FIRST_ENTRY("First Entry Behavior", Material.LIME_DYE),
        WORLD_MANAGEMENT("World Management", Material.GRASS_BLOCK),
        STORAGE_DEBUG("Storage & Debug", Material.REDSTONE);

        final String title;
        final Material icon;

        Category(String title, Material icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private static final int[] CONTENT_SLOTS = buildContentSlots();
    private static final int SLOT_BACK = 49;

    private final SafeWorldsInventoryPlugin plugin;
    private final GuiManager guis;
    private final Category category;
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new ConcurrentHashMap<>();
    private int cursor;

    public SettingsGui(SafeWorldsInventoryPlugin plugin, GuiManager guis, Category category) {
        super(category == null ? "&8Settings" : "&8Settings: " + category.title, 6);
        this.plugin = plugin;
        this.guis = guis;
        this.category = category;
        if (category == null) {
            renderRoot();
        } else {
            renderCategory();
        }
        fillEmpty();
    }

    private ConfigManager config() {
        return plugin.configManager();
    }

    // ----- root -------------------------------------------------------------

    private void renderRoot() {
        int i = 0;
        for (Category c : Category.values()) {
            int slot = CONTENT_SLOTS[i++];
            set(slot, item(c.icon, "&a" + c.title, "&7Click to manage these settings."));
            actions.put(slot, e -> guis.openSettingsCategory((Player) e.getWhoClicked(), c));
        }
        set(SLOT_BACK, item(Material.ARROW, "&7Back", "&7Return to the main menu."));
        actions.put(SLOT_BACK, e -> guis.openMain((Player) e.getWhoClicked()));
    }

    // ----- categories -------------------------------------------------------

    private void renderCategory() {
        cursor = 0;
        switch (category) {
            case SEPARATED -> renderSeparated();
            case SAFETY -> renderSafety();
            case FIRST_ENTRY -> renderFirstEntry();
            case WORLD_MANAGEMENT -> renderWorldManagement();
            case STORAGE_DEBUG -> renderStorageDebug();
        }
        set(SLOT_BACK, item(Material.ARROW, "&7Back", "&7Return to settings."));
        actions.put(SLOT_BACK, e -> guis.openSettingsRoot((Player) e.getWhoClicked()));
    }

    private void renderSeparated() {
        separated("separate.inventory", "Inventory", "Main inventory contents (36 slots).");
        separated("separate.armor", "Armor", "Worn armor pieces.");
        separated("separate.offhand", "Offhand", "Offhand (shield) slot.");
        separated("separate.selected-slot", "Selected hotbar slot", "Which hotbar slot is selected.");
        separated("separate.ender-chest", "Ender chest", "Ender chest contents (27 slots).");
        separated("separate.xp", "XP", "Experience level and progress.");
        separated("separate.health", "Health", "Player health.");
        separated("separate.hunger", "Hunger", "Food level.");
        separated("separate.saturation", "Saturation", "Hidden saturation.");
        separated("separate.potion-effects", "Potion effects", "Active potion effects.");
        separated("separate.gamemode", "Gamemode", "Game mode per group.");
        separated("separate.location", "Location",
                "Return to where you last stood in that world. Off by default.");
    }

    private void renderSafety() {
        boolSafe("safety.backup-before-enable", "Backup before enable",
                "Take a full backup before enabling isolation.");
        boolSafe("safety.backup-before-world-delete", "Backup before world delete",
                "Take a plugin-data backup before deleting a world.");
        boolSafe("safety.backup-before-group-change", "Backup before group change",
                "Take a backup before isolating/assigning groups.");
        boolSafe("safety.atomic-writes", "Atomic writes",
                "Write via temp file + atomic move. Strongly recommended.");
        boolSafe("safety.refuse-suspicious-empty-overwrite", "Refuse empty overwrite",
                "Refuse to overwrite real saved data with a synthetic empty state.");
        boolSafe("safety.disable-switching-on-storage-error", "Panic on storage error",
                "Auto-enable panic mode if a save/load error occurs.");
        intSetting("safety.max-backups-per-player-group", "Max backups per player/group",
                0, 100, "How many rolling per-player, per-group backups to keep.");
    }

    private void renderFirstEntry() {
        int slot = CONTENT_SLOTS[cursor++];
        FirstEntryBehavior b = config().firstEntryDefault();
        set(slot, item(Material.LIME_DYE, "&aDefault first-entry: &f" + b.name(),
                "&7EMPTY &8- group starts empty",
                "&7CLONE_CURRENT &8- copy current inventory in",
                "&7REQUIRE_ADMIN_CHOICE &8- do not arm until chosen",
                "",
                "&7Only affects FUTURE first entries.",
                "&7Existing saved states are never rewritten.",
                "&eLeft-click to cycle. Right-click for details."));
        actions.put(slot, e -> {
            Player p = (Player) e.getWhoClicked();
            if (e.getClick().isRightClick()) {
                msg(p, "&7First-entry behaviour only changes what happens the FIRST time a "
                        + "player enters a group with no saved data. It never edits existing data.");
                return;
            }
            config().set("first-entry-behavior.default", b.next().name());
            feedback(p, "Default first-entry", b.next().name());
            guis.openSettingsCategory(p, Category.FIRST_ENTRY);
        });
    }

    private void renderWorldManagement() {
        boolPlain("world-management.allow-world-create", "Allow world creation",
                "Whether worlds can be created.");
        boolPlain("world-management.allow-world-delete", "Allow world deletion",
                "Whether worlds can be deleted.");
        boolSafe("world-management.refuse-delete-if-players-inside", "Refuse delete if players inside",
                "Refuse to delete a world that still has players.");
        boolSafe("world-management.refuse-delete-default-worlds", "Refuse delete default worlds",
                "Refuse to delete the primary world and its nether/end.");
        protectedWorldsItem();
    }

    private void renderStorageDebug() {
        boolSafe("storage.autosave-on-quit", "Autosave on quit",
                "Save a player's group state when they quit.");
        boolSafe("storage.save-on-plugin-disable", "Save on disable",
                "Save online players when the plugin disables.");
        boolPlain("debug", "Debug logging", "Verbose switching logs in the console.");
    }

    // ----- setting renderers ------------------------------------------------

    /** Separation toggle: asks for confirmation while worlds are isolated. */
    private void separated(String path, String label, String help) {
        renderBool(path, label, false, true, help);
    }

    /** Safety toggle: warns when lowered below its (true) default. */
    private void boolSafe(String path, String label, String help) {
        renderBool(path, label, true, false, help);
    }

    /** Plain toggle: no extra warnings. */
    private void boolPlain(String path, String label, String help) {
        renderBool(path, label, false, false, help);
    }

    private void renderBool(String path, String label, boolean saferTrue, boolean confirmIfActive, String help) {
        int slot = CONTENT_SLOTS[cursor++];
        boolean value = config().getBoolean(path);
        set(slot, item(value ? Material.LIME_DYE : Material.GRAY_DYE,
                (value ? "&a" : "&c") + label + ": " + (value ? "ON" : "OFF"),
                "&7" + help,
                "",
                "&eLeft-click to toggle. Right-click for details."));
        actions.put(slot, e -> {
            Player p = (Player) e.getWhoClicked();
            if (e.getClick().isRightClick()) {
                msg(p, "&b" + label + "&7: " + help);
                return;
            }
            boolean newValue = !value;
            Runnable apply = () -> {
                config().set(path, newValue);
                feedback(p, label, newValue ? "ON" : "OFF");
                if (saferTrue && !newValue) {
                    msg(p, "&eWarning: '" + label + "' is safer when ON. You just turned it OFF.");
                }
                guis.openSettingsCategory(p, category);
            };
            if (confirmIfActive && isIsolationActive()) {
                List<String> info = new ArrayList<>();
                info.add("&7Isolation is currently ACTIVE.");
                info.add("&7Changing '" + label + "' only affects FUTURE saves/loads.");
                info.add("&7Players keep what they are holding right now.");
                if (!newValue) {
                    info.add("&eFrom then on it is shared between all worlds.");
                }
                guis.openConfirm(p, "&2Change while active?", info,
                        pp -> apply.run(),
                        pp -> guis.openSettingsCategory(pp, category));
            } else {
                apply.run();
            }
        });
    }

    private void intSetting(String path, String label, int min, int max, String help) {
        int slot = CONTENT_SLOTS[cursor++];
        int value = config().getInt(path);
        set(slot, item(Material.PAPER, "&a" + label + ": &f" + value,
                "&7" + help,
                "",
                "&eLeft-click +1, Right-click -1",
                "&eShift for steps of 5. Clamp [" + min + ", " + max + "]."));
        actions.put(slot, e -> {
            Player p = (Player) e.getWhoClicked();
            int delta = e.getClick().isShiftClick() ? 5 : 1;
            if (e.getClick().isRightClick()) {
                delta = -delta;
            }
            int newValue = Math.max(min, Math.min(max, value + delta));
            config().set(path, newValue);
            feedback(p, label, String.valueOf(newValue));
            guis.openSettingsCategory(p, category);
        });
    }

    private void protectedWorldsItem() {
        int slot = CONTENT_SLOTS[cursor++];
        List<String> protectedWorlds = config().worldManagement().protectedWorlds();
        List<String> lore = new ArrayList<>();
        lore.add("&7Protected worlds cannot be deleted.");
        lore.add("&7Current list:");
        if (protectedWorlds.isEmpty()) {
            lore.add("&8  (none)");
        } else {
            for (String w : protectedWorlds) {
                lore.add("&8  - &7" + w);
            }
        }
        lore.add("");
        lore.add("&eClick to add/remove a world by name (chat).");
        set(slot, item(Material.BARRIER, "&aProtected worlds", lore));
        actions.put(slot, e -> {
            Player p = (Player) e.getWhoClicked();
            plugin.chatInput().await(p, "&eType a world name to toggle its protected status",
                    input -> {
                        List<String> list = new ArrayList<>(config().worldManagement().protectedWorlds());
                        if (list.removeIf(w -> w.equalsIgnoreCase(input))) {
                            msg(p, "&7Removed '" + input + "' from protected worlds.");
                        } else {
                            list.add(input);
                            msg(p, "&aAdded '" + input + "' to protected worlds.");
                        }
                        config().setProtectedWorlds(list);
                        guis.openSettingsCategory(p, Category.WORLD_MANAGEMENT);
                    },
                    () -> guis.openSettingsCategory(p, Category.WORLD_MANAGEMENT));
        });
    }

    // ----- helpers ----------------------------------------------------------

    private boolean isIsolationActive() {
        if (!config().isEnabled()) {
            return false;
        }
        for (World w : Bukkit.getWorlds()) {
            if (!plugin.switchService().resolveGroup(w.getName())
                    .equals(plugin.worldGroups().defaultGroup())) {
                return true;
            }
        }
        return false;
    }

    private void feedback(Player p, String label, String value) {
        msg(p, "&aUpdated &f" + label + "&a to &f" + value + "&a and saved.");
    }

    private void msg(Player p, String legacy) {
        p.sendMessage(Text.of(plugin.messages().prefix() + legacy));
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Consumer<InventoryClickEvent> action = actions.get(event.getSlot());
        if (action != null && guis.allowed((Player) event.getWhoClicked(), Permissions.SETTINGS)) {
            action.accept(event);
        }
    }

    private static int[] buildContentSlots() {
        // Rows 1..4, columns 1..7 -> a framed content area (28 slots).
        List<Integer> slots = new ArrayList<>();
        for (int row = 1; row <= 4; row++) {
            for (int col = 1; col <= 7; col++) {
                slots.add(row * 9 + col);
            }
        }
        int[] arr = new int[slots.size()];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = slots.get(i);
        }
        return arr;
    }
}
