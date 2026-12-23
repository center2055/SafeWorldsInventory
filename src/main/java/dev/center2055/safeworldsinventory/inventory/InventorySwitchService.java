package dev.center2055.safeworldsinventory.inventory;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.ConfigManager;
import dev.center2055.safeworldsinventory.config.FirstEntryBehavior;
import dev.center2055.safeworldsinventory.config.MessageManager;
import dev.center2055.safeworldsinventory.config.SeparationSettings;
import dev.center2055.safeworldsinventory.group.WorldGroupService;
import dev.center2055.safeworldsinventory.platform.PlatformScheduler;
import dev.center2055.safeworldsinventory.state.LiveGroup;
import dev.center2055.safeworldsinventory.state.PlayerState;
import dev.center2055.safeworldsinventory.state.PlayerStateStorage;
import dev.center2055.safeworldsinventory.state.StateStorageException;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * The switching engine. Everything funnels through {@link #sync}: compare the group the player's
 * inventory belongs to ({@link LiveGroup}) with the group of the world they are in, and if they
 * differ, save the old group and load the new one. If anything goes wrong the player keeps what
 * they have.
 *
 * <p>A mapped group only counts once it is "armed", meaning its first-entry behaviour is EMPTY or
 * CLONE_CURRENT. Until an admin has made that choice its worlds behave like the default group.
 */
public final class InventorySwitchService {

    private final SafeWorldsInventoryPlugin plugin;
    private final ConfigManager config;
    private final MessageManager messages;
    private final WorldGroupService groups;
    private final PlayerStateStorage storage;
    private final PlatformScheduler scheduler;
    private final LiveGroup liveGroup;

    /** Guards against a switch triggering another one, e.g. through a plugin reacting to it. */
    private final Set<UUID> switching = ConcurrentHashMap.newKeySet();

    /** Where players stood just before they changed worlds; only filled while locations are separated. */
    private final Map<UUID, Location> departures = new ConcurrentHashMap<>();

    /** Last successful load per player, for /swi debug. */
    private final Map<UUID, Long> lastLoad = new ConcurrentHashMap<>();

    public InventorySwitchService(SafeWorldsInventoryPlugin plugin, ConfigManager config,
                                  MessageManager messages, WorldGroupService groups,
                                  PlayerStateStorage storage, PlatformScheduler scheduler) {
        this.plugin = plugin;
        this.config = config;
        this.messages = messages;
        this.groups = groups;
        this.storage = storage;
        this.scheduler = scheduler;
        this.liveGroup = new LiveGroup(plugin);
    }

    // ----- group resolution -------------------------------------------------

    /** The group a world resolves to for switching purposes; un-armed groups count as default. */
    public String resolveGroup(String worldName) {
        String group = groups.groupForWorld(worldName);
        if (group.equals(groups.defaultGroup())
                || config.firstEntryFor(group) == FirstEntryBehavior.REQUIRE_ADMIN_CHOICE) {
            return groups.defaultGroup();
        }
        return group;
    }

    /**
     * The group the inventory a player is carrying belongs to. Must be called on the player's
     * owning thread.
     */
    public String liveGroupOf(Player player) {
        String tagged = liveGroup.get(player);
        if (tagged != null) {
            return tagged;
        }
        // Never tagged: new to the plugin, or last seen under 1.0.0. If this group already has saved
        // data, 1.0.0 switched the player into it. Either way nothing old is loaded over what they have.
        String here = resolveGroup(player.getWorld().getName());
        return storage.hasState(player.getUniqueId(), here) ? here : groups.defaultGroup();
    }

    // ----- entry points -----------------------------------------------------

    /**
     * Make the player's inventory match the world they are in. Safe to call at any time on the
     * player's owning thread; does nothing if it already matches.
     */
    public void sync(Player player) {
        UUID id = player.getUniqueId();
        Location left = departures.remove(id);
        // A dead player is switched once they respawn: their items are gone or about to drop.
        if (!config.isActive() || player.isDead() || !switching.add(id)) {
            return;
        }
        try {
            String live = liveGroupOf(player);
            String wanted = resolveGroup(player.getWorld().getName());
            if (live.equals(wanted)) {
                liveGroup.set(player, live);
            } else {
                transition(player, live, wanted, left);
            }
        } catch (RuntimeException unexpected) {
            failClosed(player, "switching inventories", unexpected);
        } finally {
            switching.remove(id);
        }
    }

    /** Re-check every online player, e.g. after a world was isolated or the plugin was enabled. */
    public void syncAllOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            scheduler.runAtEntity(player, () -> sync(player), () -> {
            });
        }
    }

    /** Remember where a player stood before leaving a world, or forget it with null. */
    public void rememberDeparture(Player player, Location from) {
        if (from == null) {
            departures.remove(player.getUniqueId());
        } else if (config.separation().location() && config.isActive()) {
            departures.put(player.getUniqueId(), from.clone());
        }
    }

    /**
     * Save the player's current state on quit. The server's own playerdata stays authoritative for
     * whoever rejoins; this keeps the plugin's copy (and its backups) current.
     */
    public void handleQuit(Player player) {
        UUID id = player.getUniqueId();
        try {
            if (config.isActive() && config.storage().autosaveOnQuit()) {
                saveCurrent(player);
            }
        } catch (StateStorageException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save " + player.getName() + "'s inventory on quit", e);
        } finally {
            departures.remove(id);
            lastLoad.remove(id);
        }
    }

    /** Save everyone when the plugin is disabled. */
    public void saveAllOnline() {
        // On Folia the regions have already stopped, and the server saves the inventories itself.
        if (scheduler.isFolia() || !config.isActive() || !config.storage().saveOnPluginDisable()) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                saveCurrent(player);
            } catch (StateStorageException | RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE,
                        "Failed to save " + player.getName() + "'s inventory on disable", e);
            }
        }
    }

    // ----- the switch -------------------------------------------------------

    private void transition(Player player, String from, String to, Location left) {
        UUID id = player.getUniqueId();
        SeparationSettings sep = config.separation();

        // 1. Save what the player has. If that fails, nothing else happens.
        List<ItemStack> overflow = sep.inventory() ? LooseItems.tuckAway(player) : List.of();
        PlayerState current;
        try {
            boolean leftThatGroup = left != null && left.getWorld() != null
                    && resolveGroup(left.getWorld().getName()).equals(from);
            current = PlayerState.capture(player, from, sep, plugin.versionString(), leftThatGroup ? left : null);
            current.setOverflow(overflow);
            storage.save(id, from, current, sep, config.safety());
        } catch (StateStorageException e) {
            LooseItems.giveBack(player, overflow);
            failClosed(player, "saving your previous inventory", e);
            return;
        }

        // 2. Find what they should have.
        PlayerState target;
        try {
            target = storage.load(id, to);
        } catch (StateStorageException e) {
            LooseItems.giveBack(player, overflow);
            failClosed(player, "loading your inventory", e);
            return;
        }
        boolean firstEntry = target == null;
        boolean keep = false;
        if (firstEntry) {
            // The default group is never armed, so it only starts empty if that is the global default.
            keep = config.firstEntryFor(to) != FirstEntryBehavior.EMPTY;
            target = keep
                    ? PlayerState.capture(player, to, sep, plugin.versionString(), null)
                    : PlayerState.empty(id, player.getName(), to, sep, plugin.versionString(),
                            player.getWorld().getName());
        }

        // 3. Hand it over. If that fails half way, put back what they had.
        try {
            if (!keep) {
                target.applyTo(player, sep);
            }
        } catch (RuntimeException e) {
            current.applyTo(player, sep);
            failClosed(player, "applying your inventory", e);
            return;
        }
        liveGroup.set(player, to);
        lastLoad.put(id, System.currentTimeMillis());

        if (firstEntry) {
            try {
                storage.save(id, to, target, sep, config.safety());
            } catch (StateStorageException e) {
                plugin.getLogger().warning("Could not save the initial state of " + player.getName() + "/" + to
                        + ": " + e.getMessage());
            }
        }
        if (left != null) {
            Location back = target.locationIn(player.getWorld(), sep);
            if (back != null) {
                // Next tick: the teleport that brought the player here has to finish first.
                scheduler.runAtEntityLater(player, () -> player.teleportAsync(back), () -> {
                }, 1L);
            }
        }
        // Another plugin may have moved the player on while this was running.
        scheduler.runAtEntityLater(player, () -> sync(player), () -> {
        }, 1L);
        if (config.isDebug()) {
            plugin.getLogger().info("[debug] " + player.getName() + ": " + from + " -> " + to
                    + (firstEntry ? " (first entry, " + config.firstEntryFor(to) + ")" : ""));
        }
    }

    private void saveCurrent(Player player) throws StateStorageException {
        String group = liveGroupOf(player);
        SeparationSettings sep = config.separation();
        boolean atHome = resolveGroup(player.getWorld().getName()).equals(group);
        storage.save(player.getUniqueId(), group,
                PlayerState.capture(player, group, sep, plugin.versionString(), atHome ? player.getLocation() : null),
                sep, config.safety());
    }

    // ----- fail-closed handling ---------------------------------------------

    private void failClosed(Player player, String action, Throwable error) {
        plugin.getLogger().log(Level.SEVERE, "Failed while " + action + " (" + player.getName()
                + "). Their current inventory was KEPT.", error);
        messages.send(player, "switching.error-fail-closed");
        boolean suspend = config.safety().disableSwitchingOnStorageError() && !config.isPanic();
        if (suspend) {
            config.setPanic(true);
            plugin.getLogger().severe("Panic mode enabled because of this error: inventory switching is suspended. "
                    + "No data was deleted. Fix the cause, then run /swi panic to resume.");
        }
        for (Player admin : Bukkit.getOnlinePlayers()) {
            if (admin.hasPermission("safeworldsinventory.panic")) {
                messages.send(admin, suspend ? "switching.admin-alert-panic" : "switching.admin-alert",
                        MessageManager.p("player", player.getName()));
            }
        }
    }

    // ----- admin restore ----------------------------------------------------

    /** LIVE: handed to the player now. STORED: they get it when they next enter the group. */
    public enum RestoreOutcome { LIVE, STORED, NO_BACKUP, ERROR }

    /**
     * Restore a saved backup for an online player. If they are currently using that group they get
     * it right away, otherwise only the group's saved state is replaced and what they are carrying
     * is left alone. The replaced state is backed up first, so a restore can be undone.
     */
    public void restore(Player player, String group, String backupId, Consumer<RestoreOutcome> callback) {
        UUID id = player.getUniqueId();
        scheduler.runAtEntity(player, () -> {
            try {
                String text = storage.readBackup(id, group, backupId);
                if (text == null) {
                    callback.accept(RestoreOutcome.NO_BACKUP);
                    return;
                }
                PlayerState backup = PlayerStateStorage.parse(text); // refuse damaged backups up front
                boolean live = liveGroupOf(player).equals(group);
                if (live) {
                    LooseItems.giveBack(player, LooseItems.tuckAway(player));
                    saveCurrent(player);
                }
                storage.replace(id, group, text, config.safety());
                if (live) {
                    backup.applyTo(player, config.separation());
                    lastLoad.put(id, System.currentTimeMillis());
                }
                callback.accept(live ? RestoreOutcome.LIVE : RestoreOutcome.STORED);
            } catch (StateStorageException | RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Restore failed for " + player.getName(), e);
                callback.accept(RestoreOutcome.ERROR);
            }
        }, () -> callback.accept(RestoreOutcome.ERROR));
    }

    public long lastLoadTime(UUID id) {
        return lastLoad.getOrDefault(id, 0L);
    }
}
