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
import java.util.EnumSet;
import java.util.List;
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

    /** Capture the currently-enabled categories from a live player. */
    public static PlayerState capture(Player player, String group, SeparationSettings s,
                                      String pluginVersion) {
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
            st.health = player.getHealth();
            st.present.add(Category.HEALTH);
        }
        if (Category.HUNGER.enabledIn(s)) {
            st.foodLevel = player.getFoodLevel();
            st.present.add(Category.HUNGER);
        }
        if (Category.SATURATION.enabledIn(s)) {
            st.saturation = player.getSaturation();
            st.present.add(Category.SATURATION);
        }
        if (Category.POTION_EFFECTS.enabledIn(s)) {
            st.potionEffects = new ArrayList<>(player.getActivePotionEffects());
            st.present.add(Category.POTION_EFFECTS);
        }
        if (Category.GAMEMODE.enabledIn(s)) {
            st.gameMode = player.getGameMode();
            st.present.add(Category.GAMEMODE);
        }
        if (Category.LOCATION.enabledIn(s)) {
            Location loc = player.getLocation();
            if (loc.getWorld() != null) {
                st.locWorld = loc.getWorld().getName();
                st.locX = loc.getX();
                st.locY = loc.getY();
                st.locZ = loc.getZ();
                st.locYaw = loc.getYaw();
                st.locPitch = loc.getPitch();
                st.present.add(Category.LOCATION);
            }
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
     * Apply the present-and-enabled categories to the player. Must be called on
     * the player's owning thread (entity scheduler on Folia / main on Paper).
     */
    @SuppressWarnings("deprecation")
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
        if (isEnabledAndPresent(Category.SELECTED_SLOT, s)) {
            inv.setHeldItemSlot(Math.max(0, Math.min(8, selectedSlot)));
        }
        if (isEnabledAndPresent(Category.ENDER_CHEST, s)) {
            player.getEnderChest().setContents(fit(enderChest, player.getEnderChest().getSize()));
        }
        if (isEnabledAndPresent(Category.XP, s)) {
            player.setLevel(Math.max(0, xpLevel));
            player.setExp(Math.max(0f, Math.min(1f, xpProgress)));
            player.setTotalExperience(Math.max(0, totalExperience));
        }
        if (isEnabledAndPresent(Category.HEALTH, s)) {
            double max = 20.0;
            try {
                max = player.getMaxHealth();
            } catch (Throwable ignored) {
                // Keep the conservative default.
            }
            player.setHealth(Math.max(0.0, Math.min(health, max)));
        }
        if (isEnabledAndPresent(Category.HUNGER, s)) {
            player.setFoodLevel(Math.max(0, Math.min(20, foodLevel)));
        }
        if (isEnabledAndPresent(Category.SATURATION, s)) {
            player.setSaturation(Math.max(0f, saturation));
        }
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
        if (isEnabledAndPresent(Category.GAMEMODE, s) && gameMode != null) {
            player.setGameMode(gameMode);
        }
        if (isEnabledAndPresent(Category.LOCATION, s) && locWorld != null) {
            World w = Bukkit.getWorld(locWorld);
            // SAME-WORLD ONLY: never teleport across worlds during an inventory
            // switch. A cross-world teleport would itself fire another world-change
            // event and cause an infinite back-and-forth loop. Restoring a position
            // only makes sense (and is only safe) within the player's current world.
            if (w != null && w.equals(player.getWorld())) {
                Location loc = new Location(w, locX, locY, locZ, locYaw, locPitch);
                // teleportAsync is the cross-region-safe teleport on both Paper and Folia.
                player.teleportAsync(loc);
            }
        }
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

    /** Deserialize a state from a saved YAML section tree. */
    @SuppressWarnings("unchecked")
    public static PlayerState read(ConfigurationSection root) {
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
        }
        if (st.present.contains(Category.ARMOR)) {
            st.armor = readItems(root, "armor", 4);
        }
        if (st.present.contains(Category.OFFHAND)) {
            st.offhand = root.getItemStack("offhand");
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
                if (o instanceof PotionEffect pe) {
                    st.potionEffects.add(pe);
                }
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
        if (size <= 0 || size > 256) {
            size = defaultSize;
        }
        ItemStack[] out = new ItemStack[size];
        if (sec != null) {
            ConfigurationSection itemsSec = sec.getConfigurationSection("items");
            if (itemsSec != null) {
                for (String k : itemsSec.getKeys(false)) {
                    try {
                        int idx = Integer.parseInt(k);
                        if (idx >= 0 && idx < size) {
                            out[idx] = itemsSec.getItemStack(k);
                        }
                    } catch (NumberFormatException ignored) {
                        // Skip malformed index keys.
                    }
                }
            }
        }
        return out;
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
        return allEmpty(storage) && allEmpty(armor) && allEmpty(enderChest)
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

    public UUID uuid() {
        return uuid;
    }

    public String name() {
        return name;
    }

    public String group() {
        return group;
    }

    public long savedAt() {
        return savedAt;
    }

    public String sourceWorld() {
        return sourceWorld;
    }

    public Set<Category> present() {
        return EnumSet.copyOf(present.isEmpty() ? EnumSet.noneOf(Category.class) : present);
    }

    public boolean fromLivePlayer() {
        return fromLivePlayer;
    }
}
