package dev.center2055.safeworldsinventory.state;

import dev.center2055.safeworldsinventory.config.SeparationSettings;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A snapshot of one player's separable state for one inventory group.
 *
 * <p>Built three ways:
 * <ul>
 *   <li>{@link #capture} &mdash; from a live, fully-loaded player. Items are
 *       cloned so the snapshot is independent of the player's live inventory.</li>
 *   <li>{@link #empty} &mdash; a clean state for a fresh isolated group.</li>
 *   <li>{@link #read} &mdash; deserialized from a saved YAML file.</li>
 * </ul>
 *
 * <p>Only the categories that are actually meaningful are recorded in
 * {@link #present()}. When applying, a category is written to the player only
 * if it is both enabled in the current {@link SeparationSettings} and present
 * in this snapshot &mdash; so enabling a new toggle never clobbers a value that
 * was never separated before.
 */
public final class PlayerState {

    // metadata
    private UUID uuid;
    private String name = "";
    private String group = "";
    private long savedAt;
    private String mcVersion = "";
    private String pluginVersion = "";
    private String sourceWorld = "";

    // data
    private ItemStack[] storage = new ItemStack[36];
    private ItemStack[] armor = new ItemStack[4];
    private ItemStack offhand;
    private int selectedSlot;
    private ItemStack[] enderChest = new ItemStack[27];
    private int xpLevel;
    private float xpProgress;
    private int totalExperience;
    private double health = 20.0;
    private int foodLevel = 20;
    private float saturation = 5.0f;
    private List<PotionEffect> potionEffects = new ArrayList<>();
    private GameMode gameMode = GameMode.SURVIVAL;
    private String locWorld;
    private double locX, locY, locZ;
    private float locYaw, locPitch;

    /**
     * Items that were on the cursor or in the crafting grid and did not fit into the inventory any
     * more. They belong to this group and are handed back when the player returns to it.
     */
    private List<ItemStack> overflow = new ArrayList<>();

    private final EnumSet<Category> present = EnumSet.noneOf(Category.class);

    /**
     * True only when this snapshot was captured from a live, in-world player.
     * Programmatically-built empty states set this false so the storage layer
     * can refuse to overwrite real saved data with a synthetic empty state.
     */
    private boolean fromLivePlayer;

    private PlayerState() {
    }

    // ----- factories --------------------------------------------------------

    /**
     * Capture the currently-enabled categories from a live player.
     *
     * @param location where the player stood in this group's world, or null if unknown
     */
    public static PlayerState capture(Player player, String group, SeparationSettings s,
                                      String pluginVersion, Location location) {
        // A dead player has 0 health and may still carry effects. Restoring that later would kill
        // them on arrival, so what is saved is the state they will respawn with.
        boolean dead = player.isDead() || player.getHealth() <= 0;
        PlayerState st = new PlayerState();
        st.uuid = player.getUniqueId();
        st.name = player.getName();
        st.group = group;
        st.savedAt = System.currentTimeMillis();
        st.mcVersion = Bukkit.getBukkitVersion();
        st.pluginVersion = pluginVersion;
        World w = player.getWorld();
        st.sourceWorld = w != null ? w.getName() : "";
        st.fromLivePlayer = true;

        PlayerInventory inv = player.getInventory();
        if (Category.INVENTORY.enabledIn(s)) {
            st.storage = cloneAll(inv.getStorageContents());
            st.present.add(Category.INVENTORY);
        }
        if (Category.ARMOR.enabledIn(s)) {
            st.armor = cloneAll(inv.getArmorContents());
            st.present.add(Category.ARMOR);
        }
        if (Category.OFFHAND.enabledIn(s)) {
            st.offhand = clone(inv.getItemInOffHand());
            st.present.add(Category.OFFHAND);
        }
        if (Category.SELECTED_SLOT.enabledIn(s)) {
            st.selectedSlot = inv.getHeldItemSlot();
            st.present.add(Category.SELECTED_SLOT);
        }
        if (Category.ENDER_CHEST.enabledIn(s)) {
            st.enderChest = cloneAll(player.getEnderChest().getContents());
            st.present.add(Category.ENDER_CHEST);
        }
        if (Category.XP.enabledIn(s)) {
            st.xpLevel = player.getLevel();
            st.xpProgress = player.getExp();
            st.totalExperience = player.getTotalExperience();
            st.present.add(Category.XP);
        }
        if (Category.HEALTH.enabledIn(s)) {
            st.health = dead ? 20.0 : player.getHealth();
            st.present.add(Category.HEALTH);
        }
        if (Category.HUNGER.enabledIn(s)) {
            st.foodLevel = dead ? 20 : player.getFoodLevel();
            st.present.add(Category.HUNGER);
        }
        if (Category.SATURATION.enabledIn(s)) {
            st.saturation = dead ? 5.0f : player.getSaturation();
            st.present.add(Category.SATURATION);
        }
        if (Category.POTION_EFFECTS.enabledIn(s)) {
            st.potionEffects = dead ? new ArrayList<>() : new ArrayList<>(player.getActivePotionEffects());
            st.present.add(Category.POTION_EFFECTS);
        }
        if (Category.GAMEMODE.enabledIn(s)) {
            st.gameMode = player.getGameMode();
            st.present.add(Category.GAMEMODE);
        }
        if (Category.LOCATION.enabledIn(s) && location != null && location.getWorld() != null) {
            st.locWorld = location.getWorld().getName();
            st.locX = location.getX();
            st.locY = location.getY();
            st.locZ = location.getZ();
            st.locYaw = location.getYaw();
            st.locPitch = location.getPitch();
            st.present.add(Category.LOCATION);
        }
        return st;
    }

    /** A clean, empty state for the given enabled categories (first-entry EMPTY). */
    public static PlayerState empty(UUID uuid, String name, String group, SeparationSettings s,
                                    String pluginVersion, String sourceWorld) {
        PlayerState st = new PlayerState();
        st.uuid = uuid;
        st.name = name;
        st.group = group;
        st.savedAt = System.currentTimeMillis();
        st.mcVersion = Bukkit.getBukkitVersion();
        st.pluginVersion = pluginVersion;
        st.sourceWorld = sourceWorld != null ? sourceWorld : "";
        st.fromLivePlayer = false;
        st.gameMode = Bukkit.getDefaultGameMode();
        // Values stay at their clean defaults. Mark item/xp/etc. categories as
        // present so applying this state will actually clear them.
        for (Category c : Category.values()) {
            if (c.enabledIn(s) && c != Category.LOCATION) {
                st.present.add(c);
            }
        }
        return st;
    }

    // ----- apply ------------------------------------------------------------

    /**
     * Apply the present-and-enabled categories to the player. Must be called on the player's owning
     * thread. {@link Category#LOCATION} is not applied here, see {@link #locationIn}.
     */
    @SuppressWarnings("deprecation") // getMaxHealth: the attribute constant was renamed in 1.21.3
    public void applyTo(Player player, SeparationSettings s) {
        PlayerInventory inv = player.getInventory();
        if (isEnabledAndPresent(Category.INVENTORY, s)) {
            inv.setStorageContents(fit(storage, inv.getStorageContents().length));
        }
        if (isEnabledAndPresent(Category.ARMOR, s)) {
            inv.setArmorContents(fit(armor, 4));
        }
        if (isEnabledAndPresent(Category.OFFHAND, s)) {
            inv.setItemInOffHand(offhand);
        }
        if (isEnabledAndPresent(Category.ENDER_CHEST, s)) {
            player.getEnderChest().setContents(fit(enderChest, player.getEnderChest().getSize()));
        }
        if (isEnabledAndPresent(Category.INVENTORY, s) && !overflow.isEmpty()) {
            Map<Integer, ItemStack> rest = inv.addItem(cloneAll(overflow.toArray(new ItemStack[0])));
            for (ItemStack item : rest.values()) {
                player.getWorld().dropItem(player.getLocation(), item);
            }
        }
        if (isEnabledAndPresent(Category.XP, s)) {
            player.setLevel(Math.max(0, xpLevel));
            player.setExp(Math.max(0f, Math.min(1f, xpProgress)));
            player.setTotalExperience(Math.max(0, totalExperience));
        }
        if (isEnabledAndPresent(Category.GAMEMODE, s) && gameMode != null) {
            player.setGameMode(gameMode);
        }
        // Effects before health: Health Boost raises the maximum the health is clamped to.
        if (isEnabledAndPresent(Category.POTION_EFFECTS, s)) {
            for (PotionEffect active : new ArrayList<>(player.getActivePotionEffects())) {
                player.removePotionEffect(active.getType());
            }
            for (PotionEffect e : potionEffects) {
                if (e != null) {
                    player.addPotionEffect(e);
                }
            }
        }
        if (isEnabledAndPresent(Category.HEALTH, s)) {
            double max = player.getMaxHealth();
            // 1.0.0 could save 0 health for a player who quit on the death screen.
            player.setHealth(health <= 0 ? max : Math.min(health, max));
        }
        if (isEnabledAndPresent(Category.HUNGER, s)) {
            player.setFoodLevel(Math.max(0, Math.min(20, foodLevel)));
        }
        if (isEnabledAndPresent(Category.SATURATION, s)) {
            player.setSaturation(Math.max(0f, saturation));
        }
        if (isEnabledAndPresent(Category.SELECTED_SLOT, s)) {
            inv.setHeldItemSlot(Math.max(0, Math.min(8, selectedSlot)));
        }
    }

    /**
     * The saved position, but only if it is inside {@code world}. Moving a player to another world
     * would trigger the next switch and send them back and forth forever.
     */
    public Location locationIn(World world, SeparationSettings s) {
        if (!isEnabledAndPresent(Category.LOCATION, s) || !world.getName().equals(locWorld)) {
            return null;
        }
        return new Location(world, locX, locY, locZ, locYaw, locPitch);
    }

    public void setOverflow(List<ItemStack> items) {
        this.overflow = new ArrayList<>(items);
    }

    private boolean isEnabledAndPresent(Category c, SeparationSettings s) {
        return c.enabledIn(s) && present.contains(c);
    }

    // ----- serialization ----------------------------------------------------

    /** Write the present categories into a fresh YAML section tree. */
    public void write(ConfigurationSection root) {
        ConfigurationSection meta = root.createSection("meta");
        meta.set("uuid", uuid != null ? uuid.toString() : null);
        meta.set("name", name);
        meta.set("group", group);
        meta.set("saved-at", savedAt);
        meta.set("mc-version", mcVersion);
        meta.set("plugin-version", pluginVersion);
        meta.set("source-world", sourceWorld);

        List<String> presentNames = new ArrayList<>();
        for (Category c : present) {
            presentNames.add(c.name());
        }
        root.set("present", presentNames);

        if (present.contains(Category.INVENTORY)) {
            writeItems(root, "inventory", storage);
            if (!overflow.isEmpty()) {
                writeItems(root, "overflow", overflow.toArray(new ItemStack[0]));
            }
        }
        if (present.contains(Category.ARMOR)) {
            writeItems(root, "armor", armor);
        }
        if (present.contains(Category.OFFHAND)) {
            if (offhand != null && !offhand.getType().isAir()) {
                root.set("offhand", offhand);
            }
        }
        if (present.contains(Category.SELECTED_SLOT)) {
            root.set("selected-slot", selectedSlot);
        }
        if (present.contains(Category.ENDER_CHEST)) {
            writeItems(root, "ender-chest", enderChest);
        }
        if (present.contains(Category.XP)) {
            root.set("xp.level", xpLevel);
            root.set("xp.progress", (double) xpProgress);
            root.set("xp.total", totalExperience);
        }
        if (present.contains(Category.HEALTH)) {
            root.set("health", health);
        }
        if (present.contains(Category.HUNGER)) {
            root.set("food-level", foodLevel);
        }
        if (present.contains(Category.SATURATION)) {
            root.set("saturation", (double) saturation);
        }
        if (present.contains(Category.POTION_EFFECTS)) {
            root.set("potion-effects", new ArrayList<>(potionEffects));
        }
        if (present.contains(Category.GAMEMODE)) {
            root.set("gamemode", gameMode != null ? gameMode.name() : GameMode.SURVIVAL.name());
        }
        if (present.contains(Category.LOCATION) && locWorld != null) {
            root.set("location.world", locWorld);
            root.set("location.x", locX);
            root.set("location.y", locY);
            root.set("location.z", locZ);
            root.set("location.yaw", (double) locYaw);
            root.set("location.pitch", (double) locPitch);
        }
    }

    /**
     * Deserialize a state from a saved YAML section tree.
     *
     * @throws IllegalArgumentException if anything in it cannot be read. Skipping an unreadable item
     *                                  would delete it with the next save, so nothing is skipped.
     */
    public static PlayerState read(ConfigurationSection root) {
        if (!root.isList("present") || !root.isConfigurationSection("meta")) {
            throw new IllegalArgumentException("not a complete player state (truncated file?)");
        }
        PlayerState st = new PlayerState();
        ConfigurationSection meta = root.getConfigurationSection("meta");
        if (meta != null) {
            String u = meta.getString("uuid");
            if (u != null) {
                try {
                    st.uuid = UUID.fromString(u);
                } catch (IllegalArgumentException ignored) {
                    // leave null; metadata only
                }
            }
            st.name = meta.getString("name", "");
            st.group = meta.getString("group", "");
            st.savedAt = meta.getLong("saved-at", 0L);
            st.mcVersion = meta.getString("mc-version", "");
            st.pluginVersion = meta.getString("plugin-version", "");
            st.sourceWorld = meta.getString("source-world", "");
        }

        for (String n : root.getStringList("present")) {
            try {
                st.present.add(Category.valueOf(n));
            } catch (IllegalArgumentException ignored) {
                // Unknown category from a newer version; ignore safely.
            }
        }

        if (st.present.contains(Category.INVENTORY)) {
            st.storage = readItems(root, "inventory", 36);
            if (root.isConfigurationSection("overflow")) {
                for (ItemStack item : readItems(root, "overflow", 0)) {
                    if (item != null) {
                        st.overflow.add(item);
                    }
                }
            }
        }
        if (st.present.contains(Category.ARMOR)) {
            st.armor = readItems(root, "armor", 4);
        }
        if (st.present.contains(Category.OFFHAND)) {
            st.offhand = readItem(root, "offhand");
        }
        if (st.present.contains(Category.SELECTED_SLOT)) {
            st.selectedSlot = root.getInt("selected-slot", 0);
        }
        if (st.present.contains(Category.ENDER_CHEST)) {
            st.enderChest = readItems(root, "ender-chest", 27);
        }
        if (st.present.contains(Category.XP)) {
            st.xpLevel = root.getInt("xp.level", 0);
            st.xpProgress = (float) root.getDouble("xp.progress", 0.0);
            st.totalExperience = root.getInt("xp.total", 0);
        }
        if (st.present.contains(Category.HEALTH)) {
            st.health = root.getDouble("health", 20.0);
        }
        if (st.present.contains(Category.HUNGER)) {
            st.foodLevel = root.getInt("food-level", 20);
        }
        if (st.present.contains(Category.SATURATION)) {
            st.saturation = (float) root.getDouble("saturation", 5.0);
        }
        if (st.present.contains(Category.POTION_EFFECTS)) {
            st.potionEffects = new ArrayList<>();
            for (Object o : root.getList("potion-effects", new ArrayList<>())) {
                if (!(o instanceof PotionEffect pe)) {
                    throw new IllegalArgumentException("unreadable potion effect: " + o);
                }
                st.potionEffects.add(pe);
            }
        }
        if (st.present.contains(Category.GAMEMODE)) {
            try {
                st.gameMode = GameMode.valueOf(root.getString("gamemode", "SURVIVAL"));
            } catch (IllegalArgumentException ex) {
                st.gameMode = GameMode.SURVIVAL;
            }
        }
        if (st.present.contains(Category.LOCATION)) {
            st.locWorld = root.getString("location.world");
            st.locX = root.getDouble("location.x");
            st.locY = root.getDouble("location.y");
            st.locZ = root.getDouble("location.z");
            st.locYaw = (float) root.getDouble("location.yaw");
            st.locPitch = (float) root.getDouble("location.pitch");
        }
        return st;
    }

    // ----- helpers ----------------------------------------------------------

    private static void writeItems(ConfigurationSection root, String key, ItemStack[] items) {
        ConfigurationSection sec = root.createSection(key);
        int size = items != null ? items.length : 0;
        sec.set("size", size);
        ConfigurationSection itemsSec = sec.createSection("items");
        if (items != null) {
            for (int i = 0; i < items.length; i++) {
                ItemStack it = items[i];
                if (it != null && !it.getType().isAir()) {
                    itemsSec.set(Integer.toString(i), it);
                }
            }
        }
    }

    private static ItemStack[] readItems(ConfigurationSection root, String key, int defaultSize) {
        ConfigurationSection sec = root.getConfigurationSection(key);
        int size = sec != null ? sec.getInt("size", defaultSize) : defaultSize;
        if (size < 0 || size > 256) {
            throw new IllegalArgumentException("invalid size " + size + " for " + key);
        }
        ItemStack[] out = new ItemStack[size];
        ConfigurationSection items = sec != null ? sec.getConfigurationSection("items") : null;
        if (items != null) {
            for (String k : items.getKeys(false)) {
                int index;
                try {
                    index = Integer.parseInt(k);
                } catch (NumberFormatException e) {
                    index = -1;
                }
                if (index < 0 || index >= size) {
                    throw new IllegalArgumentException("invalid slot '" + k + "' in " + key);
                }
                out[index] = readItem(items, k);
            }
        }
        return out;
    }

    private static ItemStack readItem(ConfigurationSection section, String key) {
        if (!section.contains(key)) {
            return null;
        }
        ItemStack item = section.getItemStack(key);
        if (item == null) {
            throw new IllegalArgumentException("unreadable item at " + section.getCurrentPath() + "." + key);
        }
        return item;
    }

    private static ItemStack[] cloneAll(ItemStack[] src) {
        if (src == null) {
            return new ItemStack[0];
        }
        ItemStack[] out = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) {
            out[i] = clone(src[i]);
        }
        return out;
    }

    private static ItemStack clone(ItemStack it) {
        return (it == null || it.getType().isAir()) ? null : it.clone();
    }

    /** Resize an array to {@code len}, copying what fits and padding with null. */
    private static ItemStack[] fit(ItemStack[] src, int len) {
        ItemStack[] out = new ItemStack[len];
        if (src != null) {
            for (int i = 0; i < len && i < src.length; i++) {
                out[i] = src[i];
            }
        }
        return out;
    }

    /** @return true if no separated item slots contain anything. */
    public boolean isItemsEmpty() {
        return overflow.isEmpty() && allEmpty(storage) && allEmpty(armor) && allEmpty(enderChest)
                && (offhand == null || offhand.getType().isAir());
    }

    private static boolean allEmpty(ItemStack[] arr) {
        if (arr == null) {
            return true;
        }
        for (ItemStack it : arr) {
            if (it != null && !it.getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    // ----- accessors --------------------------------------------------------

    /** The categories this snapshot contains. */
    public Set<Category> present() {
        return Collections.unmodifiableSet(present);
    }

    public boolean fromLivePlayer() {
        return fromLivePlayer;
    }
}
