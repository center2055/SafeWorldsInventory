package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.command.Permissions;
import dev.center2055.safeworldsinventory.config.MessageManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

/** Paginated list of every loaded world. */
public final class WorldListGui extends AbstractGui {

    private static final int PAGE_SIZE = 45;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_PREV = 48;
    private static final int SLOT_INFO = 49;
    private static final int SLOT_NEXT = 50;

    private final SafeWorldsInventoryPlugin plugin;
    private final GuiManager guis;
    private final int page;
    private final List<String> worldNames = new ArrayList<>();

    public WorldListGui(SafeWorldsInventoryPlugin plugin, GuiManager guis, int page) {
        super("&8Worlds", 6);
        this.plugin = plugin;
        this.guis = guis;
        for (World w : Bukkit.getWorlds()) {
            worldNames.add(w.getName());
        }
        int maxPage = Math.max(0, (worldNames.size() - 1) / PAGE_SIZE);
        this.page = Math.max(0, Math.min(page, maxPage));
        render();
    }

    private void render() {
        int start = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = start + i;
            if (index >= worldNames.size()) {
                break;
            }
            World w = Bukkit.getWorld(worldNames.get(index));
            if (w == null) {
                continue;
            }
            set(i, worldItem(w));
        }

        set(SLOT_BACK, item(Material.ARROW, "&7Back", "&7Return to the main menu."));
        if (page > 0) {
            set(SLOT_PREV, item(Material.PAPER, "&ePrevious page"));
        }
        set(SLOT_INFO, item(Material.MAP, "&7Page " + (page + 1),
                "&7Worlds: &f" + worldNames.size()));
        if ((page + 1) * PAGE_SIZE < worldNames.size()) {
            set(SLOT_NEXT, item(Material.PAPER, "&eNext page"));
        }
        fillEmpty();
    }

    private org.bukkit.inventory.ItemStack worldItem(World w) {
        String group = plugin.switchService().resolveGroup(w.getName());
        boolean isolated = !group.equals(plugin.worldGroups().defaultGroup());
        String mappedGroup = plugin.worldGroups().groupForWorld(w.getName());
        boolean armedDiffers = !mappedGroup.equals(group);

        List<String> lore = new ArrayList<>();
        lore.add("&7Environment: &f" + w.getEnvironment().name());
        lore.add("&7Group: &b" + mappedGroup);
        lore.add("&7Isolated: " + (isolated ? "&aYES" : "&cNO"));
        if (armedDiffers) {
            lore.add("&eMapped to '" + mappedGroup + "' but NOT armed");
            lore.add("&e(first-entry = REQUIRE_ADMIN_CHOICE).");
        }
        lore.add("&7Players: &f" + w.getPlayerCount());
        lore.add("");
        lore.add("&eClick to manage this world.");
        lore.add("&eShift-click to teleport here.");

        Material icon = switch (w.getEnvironment()) {
            case NETHER -> Material.NETHERRACK;
            case THE_END -> Material.END_STONE;
            default -> Material.GRASS_BLOCK;
        };
        return item(icon, "&a" + w.getName(), lore);
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();
        if (slot == SLOT_BACK) {
            guis.openMain(player);
            return;
        }
        if (slot == SLOT_PREV && page > 0) {
            guis.openWorldList(player, page - 1);
            return;
        }
        if (slot == SLOT_NEXT) {
            guis.openWorldList(player, page + 1);
            return;
        }
        int index = page * PAGE_SIZE + slot;
        if (slot < PAGE_SIZE && index < worldNames.size() && guis.allowed(player, Permissions.WORLDS)) {
            String worldName = worldNames.get(index);
            if (event.getClick().isShiftClick()) {
                plugin.worldManagement().teleportToSpawn(player, worldName, ok -> plugin.messages().send(player,
                        ok ? "worlds.teleported" : "worlds.not-found", MessageManager.p("world", worldName)));
            } else {
                guis.openWorldSettings(player, worldName);
            }
        }
    }
}
