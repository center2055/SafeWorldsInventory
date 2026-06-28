package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.MessageManager;
import dev.center2055.safeworldsinventory.world.WorldManagementService;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldType;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * World creation from the GUI. Each type button asks you to type a name in chat,
 * then creates that world. New worlds are NEVER isolated automatically.
 */
public final class CreateWorldGui extends AbstractGui {

    private static final int SLOT_BACK = 31;

    private final SafeWorldsInventoryPlugin plugin;
    private final GuiManager guis;
    private final Map<Integer, Consumer<Player>> actions = new ConcurrentHashMap<>();

    public CreateWorldGui(SafeWorldsInventoryPlugin plugin, GuiManager guis) {
        super("&8Create world", 4);
        this.plugin = plugin;
        this.guis = guis;
        render();
    }

    private void render() {
        if (!plugin.configManager().worldManagement().allowWorldCreate()) {
            set(13, item(Material.BARRIER, "&cWorld creation disabled",
                    "&7Enable it in Settings -> World Management."));
            set(SLOT_BACK, item(Material.ARROW, "&7Back"));
            actions.put(SLOT_BACK, p -> guis.openMain(p));
            fillEmpty();
            return;
        }

        // type buttons: each prompts for a name, then creates that world type.
        preset(10, Material.GRASS_BLOCK, "&aNormal", "normal",
                World.Environment.NORMAL, WorldType.NORMAL, false,
                "&7Standard overworld terrain.");
        preset(11, Material.SMOOTH_STONE, "&bFlat", "flat",
                World.Environment.NORMAL, WorldType.FLAT, false,
                "&7Superflat world (great for creative).");
        preset(12, Material.GLASS, "&fVoid (nothing)", "void",
                World.Environment.NORMAL, WorldType.FLAT, true,
                "&7Empty world; a small glass platform at spawn.",
                "&7Pure API generator (no NMS).");
        preset(13, Material.JUNGLE_SAPLING, "&2Large Biomes", "large-biomes",
                World.Environment.NORMAL, WorldType.LARGE_BIOMES, false,
                "&7Normal terrain with oversized biomes.");
        preset(14, Material.GOLD_BLOCK, "&6Amplified", "amplified",
                World.Environment.NORMAL, WorldType.AMPLIFIED, false,
                "&7Extreme amplified terrain.");
        preset(15, Material.NETHERRACK, "&cNether", "nether",
                World.Environment.NETHER, WorldType.NORMAL, false,
                "&7Nether environment.");
        preset(16, Material.END_STONE, "&dThe End", "end",
                World.Environment.THE_END, WorldType.NORMAL, false,
                "&7End environment.");

        set(SLOT_BACK, item(Material.ARROW, "&7Back", "&7Return to the main menu."));
        actions.put(SLOT_BACK, p -> guis.openMain(p));
        fillEmpty();
    }

    private void preset(int slot, Material icon, String name, String typeLabel,
                        World.Environment env, WorldType type, boolean voidWorld, String... help) {
        String[] lore = new String[help.length + 2];
        System.arraycopy(help, 0, lore, 0, help.length);
        lore[help.length] = "";
        lore[help.length + 1] = "&eClick, then type a name in chat.";
        set(slot, item(icon, name + " world", java.util.List.of(lore)));
        actions.put(slot, p -> plugin.chatInput().await(p,
                "&eType a name for the new &f" + typeLabel + "&e world",
                input -> create(p, input, env, type, voidWorld),
                () -> guis.openCreateWorld(p)));
    }

    private void create(Player player, String name, World.Environment env, WorldType type, boolean voidWorld) {
        plugin.messages().send(player, "createworld.creating", MessageManager.p(
                "world", name, "environment", env.name(), "type", voidWorld ? "VOID" : type.name()));
        plugin.worldManagement().createWorld(name, env, type, voidWorld, outcome -> {
            switch (outcome.result()) {
                case OK -> {
                    plugin.messages().send(player, "createworld.created", MessageManager.p(
                            "world", name, "group", plugin.worldGroups().defaultGroup()));
                    guis.openWorldList(player, 0);
                }
                case INVALID_NAME -> {
                    plugin.messages().send(player, "createworld.invalid-name");
                    guis.openCreateWorld(player);
                }
                case EXISTS -> {
                    plugin.messages().send(player, "createworld.already-exists",
                            MessageManager.p("world", name));
                    guis.openCreateWorld(player);
                }
                case DISABLED -> plugin.messages().send(player, "createworld.disabled");
                default -> {
                    plugin.messages().send(player, "createworld.failed",
                            MessageManager.p("error", outcome.result() + " " + outcome.detail()));
                    guis.openCreateWorld(player);
                }
            }
        });
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Consumer<Player> action = actions.get(event.getSlot());
        if (action != null) {
            action.accept((Player) event.getWhoClicked());
        }
    }
}
