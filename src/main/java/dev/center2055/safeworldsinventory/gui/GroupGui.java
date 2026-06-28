package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.MessageManager;
import dev.center2055.safeworldsinventory.group.GroupInfo;
import dev.center2055.safeworldsinventory.group.WorldGroupService;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Lists inventory groups. In management mode you can create groups, rename their
 * display name and delete unused/non-protected groups (never deleting player
 * data). When opened with a {@code pickForWorld}, clicking a group isolates that
 * world into it instead.
 */
public final class GroupGui extends AbstractGui {

    private static final int PAGE_SIZE = 45;
    private static final int SLOT_BACK = 45;
    private static final int SLOT_PREV = 48;
    private static final int SLOT_INFO = 49;
    private static final int SLOT_CREATE = 51;
    private static final int SLOT_NEXT = 53;

    private final SafeWorldsInventoryPlugin plugin;
    private final GuiManager guis;
    private final int page;
    private final String pickForWorld; // null => management mode
    private final List<String> groups = new ArrayList<>();

    public GroupGui(SafeWorldsInventoryPlugin plugin, GuiManager guis, int page) {
        this(plugin, guis, page, null);
    }

    public GroupGui(SafeWorldsInventoryPlugin plugin, GuiManager guis, int page, String pickForWorld) {
        super(pickForWorld == null ? "&8Inventory groups" : "&8Pick group: " + pickForWorld, 6);
        this.plugin = plugin;
        this.guis = guis;
        this.pickForWorld = pickForWorld;
        this.groups.addAll(plugin.worldGroups().groupNames());
        int maxPage = Math.max(0, (groups.size() - 1) / PAGE_SIZE);
        this.page = Math.max(0, Math.min(page, maxPage));
        render();
    }

    private void render() {
        int start = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = start + i;
            if (index >= groups.size()) {
                break;
            }
            set(i, groupItem(groups.get(index)));
        }

        set(SLOT_BACK, item(Material.ARROW, "&7Back",
                pickForWorld == null ? "&7Return to the main menu." : "&7Return to world settings."));
        if (page > 0) {
            set(SLOT_PREV, item(Material.PAPER, "&ePrevious page"));
        }
        set(SLOT_INFO, item(Material.BOOK, "&7Groups: &f" + groups.size(),
                pickForWorld == null
                        ? "&7Left-click a group to rename it."
                        : "&7Click a group to isolate '" + pickForWorld + "'."));
        if (pickForWorld == null) {
            set(SLOT_CREATE, item(Material.NETHER_STAR, "&aCreate group",
                    "&7Create a new, empty inventory group.",
                    "&7You'll type the name in chat."));
        }
        if ((page + 1) * PAGE_SIZE < groups.size()) {
            set(SLOT_NEXT, item(Material.PAPER, "&eNext page"));
        }
        fillEmpty();
    }

    private org.bukkit.inventory.ItemStack groupItem(String name) {
        GroupInfo info = plugin.worldGroups().groupInfo(name);
        int worldsUsing = plugin.worldGroups().worldsUsingGroup(name);
        int dataCount = plugin.storage().countPlayersWithGroup(name);

        List<String> lore = new ArrayList<>();
        lore.add("&7Display: &f" + info.displayName());
        lore.add("&7Protected: " + (info.protectedGroup() ? "&aYES" : "&cNO"));
        lore.add("&7Worlds using it: &f" + worldsUsing);
        lore.add("&7Players with saved data: &f" + dataCount);
        lore.add("");
        if (pickForWorld != null) {
            lore.add("&eClick to isolate '" + pickForWorld + "' into this group.");
        } else if (info.protectedGroup()) {
            lore.add("&8Protected group (no actions).");
        } else {
            lore.add("&eLeft-click: rename display name.");
            lore.add("&eRight-click: delete (if unused). Keeps player data.");
        }

        Material icon = info.protectedGroup() ? Material.BARREL : Material.CHEST;
        return item(icon, "&b" + name, lore);
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        int slot = event.getSlot();

        if (slot == SLOT_BACK) {
            if (pickForWorld == null) {
                guis.openMain(player);
            } else {
                guis.openWorldSettings(player, pickForWorld);
            }
            return;
        }
        if (slot == SLOT_PREV && page > 0) {
            guis.open(player, new GroupGui(plugin, guis, page - 1, pickForWorld));
            return;
        }
        if (slot == SLOT_NEXT) {
            guis.open(player, new GroupGui(plugin, guis, page + 1, pickForWorld));
            return;
        }
        if (slot == SLOT_CREATE && pickForWorld == null) {
            promptCreate(player);
            return;
        }

        int index = page * PAGE_SIZE + slot;
        if (slot < PAGE_SIZE && index < groups.size()) {
            handleGroupClick(player, groups.get(index), event.getClick());
        }
    }

    private void handleGroupClick(Player player, String name, ClickType click) {
        if (pickForWorld != null) {
            if (name.equals(plugin.worldGroups().defaultGroup())) {
                // Picking the default group means reverting isolation.
                plugin.worldGroups().unassignWorld(pickForWorld);
                plugin.messages().send(player, "isolate.reverted",
                        MessageManager.p("world", pickForWorld));
                guis.openWorldSettings(player, pickForWorld);
            } else {
                guis.openIsolateConfirm(player, pickForWorld, name);
            }
            return;
        }

        GroupInfo info = plugin.worldGroups().groupInfo(name);
        if (info.protectedGroup()) {
            return;
        }
        if (click.isRightClick()) {
            confirmDelete(player, name);
        } else {
            promptRename(player, name);
        }
    }

    private void promptCreate(Player player) {
        plugin.chatInput().await(player, "&eType a name for the new group",
                input -> {
                    if (!isValidGroupName(input)) {
                        plugin.messages().send(player, "createworld.invalid-name");
                        guis.openGroups(player, 0);
                        return;
                    }
                    boolean created = plugin.worldGroups().createGroup(input, input);
                    plugin.messages().send(player, created ? "group.created" : "group.exists",
                            MessageManager.p("group", input));
                    guis.openGroups(player, 0);
                },
                () -> guis.openGroups(player, 0));
    }

    private void promptRename(Player player, String name) {
        plugin.chatInput().await(player, "&eType a new display name for '" + name + "'",
                input -> {
                    plugin.configManager().set("groups." + name + ".display-name", input);
                    plugin.messages().send(player, "group.created",
                            MessageManager.p("group", name));
                    guis.openGroups(player, page);
                },
                () -> guis.openGroups(player, page));
    }

    private void confirmDelete(Player player, String name) {
        int worldsUsing = plugin.worldGroups().worldsUsingGroup(name);
        if (worldsUsing > 0) {
            plugin.messages().send(player, "group.in-use",
                    MessageManager.p("group", name, "count", String.valueOf(worldsUsing)));
            return;
        }
        List<String> info = new ArrayList<>();
        info.add("&7Delete the group mapping '" + name + "'.");
        info.add("&aSaved player data is KEPT on disk.");
        info.add("&7Only the group definition is removed.");
        guis.openConfirm(player, "&2Delete group mapping?", info,
                p -> {
                    WorldGroupService.DeleteResult result =
                            plugin.worldGroups().deleteGroupDefinition(name);
                    switch (result) {
                        case DELETED -> plugin.messages().send(p, "group.deleted-mapping",
                                MessageManager.p("group", name));
                        case PROTECTED -> plugin.messages().send(p, "group.protected",
                                MessageManager.p("group", name));
                        case IN_USE -> plugin.messages().send(p, "group.in-use",
                                MessageManager.p("group", name,
                                        "count", String.valueOf(plugin.worldGroups().worldsUsingGroup(name))));
                        case NOT_FOUND -> plugin.messages().send(p, "group.not-found",
                                MessageManager.p("group", name));
                    }
                    guis.openGroups(p, 0);
                },
                p -> guis.openGroups(p, 0));
    }

    private static boolean isValidGroupName(String name) {
        return name != null && name.matches("[A-Za-z0-9_-]{1,48}");
    }
}
