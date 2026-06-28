package dev.center2055.safeworldsinventory.inventory;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.ConfigManager;
import dev.center2055.safeworldsinventory.config.FirstEntryBehavior;
import dev.center2055.safeworldsinventory.config.MessageManager;
import dev.center2055.safeworldsinventory.config.SafetySettings;
import dev.center2055.safeworldsinventory.config.SeparationSettings;
import dev.center2055.safeworldsinventory.group.WorldGroupService;
import dev.center2055.safeworldsinventory.platform.PlatformScheduler;
import dev.center2055.safeworldsinventory.state.PlayerState;
import dev.center2055.safeworldsinventory.state.PlayerStateStorage;
import dev.center2055.safeworldsinventory.state.StateStorageException;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * The switching engine. Decides when a player crosses an inventory-group
 * boundary and performs the save-old / load-new sequence on the correct thread,
 * always failing closed (never clearing a live inventory) when anything goes
 * wrong.
 *
 * <p>Group resolution: a world's mapped group only counts if it is "armed"
 * (its effective first-entry behaviour is EMPTY or CLONE_CURRENT). A group still
 * set to REQUIRE_ADMIN_CHOICE resolves to the default group, so isolation is
 * completely inert until an admin explicitly arms it in the GUI.
 *
 * <p>{@code lastGroup} is the single source of truth for which group a player's
 * live inventory currently represents. Join, world-change, teleport and respawn
 * all funnel through {@link #ensureGroup}, which naturally de-duplicates events.
 */
public final class InventorySwitchService {

    private final SafeWorldsInventoryPlugin plugin;
    private final ConfigManager config;
    private final MessageManager messages;
    private final WorldGroupService groups;
    private final PlayerStateStorage storage;
    private final PlatformScheduler scheduler;

    /** The group each online player's live inventory currently represents. */
    private final Map<UUID, String> lastGroup = new ConcurrentHashMap<>();

    /** Players with an in-flight transition, to prevent overlap. */
    private final java.util.Set<UUID> transitioning = ConcurrentHashMap.newKeySet();

    /** Last successful load time per player, for /swi debug. */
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
    }

    // ----- group resolution -------------------------------------------------

    /**
     * The group a world resolves to for switching purposes. Un-armed
     * (REQUIRE_ADMIN_CHOICE) groups resolve to the default group.
     */
    public String resolveGroup(String worldName) {
        String g = groups.groupForWorld(worldName);
        if (g.equals(groups.defaultGroup())) {
            return g;
        }
        FirstEntryBehavior behavior = config.firstEntryFor(g);
        return behavior == FirstEntryBehavior.REQUIRE_ADMIN_CHOICE ? groups.defaultGroup() : g;
    }

    public String resolveGroup(World world) {
        return world != null ? resolveGroup(world.getName()) : groups.defaultGroup();
    }

    // ----- event entry points ----------------------------------------------

    /**
     * Set a player's tracked group to their current world WITHOUT loading or
     * applying anything. Used when the plugin is enabled or resumed from panic
     * mid-session, so a later world change saves to the correct old group instead
     * of contaminating the default group.
     */
    public void initTracking(Player player) {
        lastGroup.put(player.getUniqueId(), resolveGroup(player.getWorld()));
    }

    /** Initialise tracking for every online player (mid-session enable/resume). */
    public void initTrackingForOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            initTracking(player);
        }
    }

    /** Player joined: initialise tracking; load isolated data if it exists. */
    public void handleJoin(Player player) {
        if (!config.isActive()) {
            return;
        }
        UUID id = player.getUniqueId();
        scheduler.runAtEntity(player, () -> {
            String group = resolveGroup(player.getWorld());
            lastGroup.put(id, group);
            // Default group: vanilla playerdata is authoritative on join -- never
            // overwrite the just-restored inventory. Only an isolated group with
            // existing saved data is applied (idempotent with vanilla).
            if (group.equals(groups.defaultGroup())) {
                return;
            }
            if (!transitioning.add(id)) {
                return;
            }
            try {
                PlayerState target = storage.load(id, group);
                if (target != null) {
                    applyState(player, target);
                    lastLoad.put(id, System.currentTimeMillis());
                }
                // No saved data -> keep the vanilla-restored inventory; do not write.
            } catch (StateStorageException e) {
                failClosed(player, "loading your inventory on join", e);
            } finally {
                transitioning.remove(id);
            }
        }, () -> {
        });
    }

    /** Player changed world (or was teleported across worlds). */
    public void handleWorldChange(Player player) {
        if (!config.isActive()) {
            return;
        }
        UUID id = player.getUniqueId();
        scheduler.runAtEntity(player, () -> ensureGroup(player, resolveGroup(player.getWorld())),
                () -> {
                });
    }

    /** Player respawned (possibly into a different world/group). */
    public void handleRespawn(Player player) {
        if (!config.isActive()) {
            return;
        }
        // One tick later so the respawn location/world is settled.
        scheduler.runAtEntityLater(player,
                () -> ensureGroup(player, resolveGroup(player.getWorld())),
                () -> {
                }, 1L);
    }

    /** Player quit: save their current state to their current group. */
    public void handleQuit(Player player) {
        if (!config.isActive() || !config.storage().autosaveOnQuit()) {
            lastGroup.remove(player.getUniqueId());
            lastLoad.remove(player.getUniqueId());
            return;
        }
        UUID id = player.getUniqueId();
        String group = lastGroup.getOrDefault(id, resolveGroup(player.getWorld()));
        // Quit events already run on the player's owning thread (main on Paper,
        // region on Folia), so capture synchronously here.
        try {
            saveCurrent(player, group);
        } catch (StateStorageException e) {
            plugin.getLogger().log(Level.SEVERE,
                    "Failed to save inventory on quit for " + player.getName()
                            + " (group " + group + ")", e);
        } catch (RuntimeException e) {
            // e.g. a wrong-thread access on Folia; never let it break the quit.
            plugin.getLogger().log(Level.SEVERE,
                    "Unexpected error saving inventory on quit for " + player.getName(), e);
        } finally {
            lastGroup.remove(id);
            lastLoad.remove(id);
        }
    }

    /**
     * Best-effort save of all online players (plugin disable). On Paper this runs
     * synchronously on the main thread. On Folia, per-entity capture during
     * disable is not reliably schedulable, so we only save players we can reach
     * on the current thread and log the rest.
     */
    public void saveAllOnline() {
        if (!config.isActive() || !config.storage().saveOnPluginDisable()) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            String group = lastGroup.getOrDefault(player.getUniqueId(), resolveGroup(player.getWorld()));
            try {
                saveCurrent(player, group);
            } catch (StateStorageException e) {
                plugin.getLogger().log(Level.SEVERE,
                        "Failed to save inventory on disable for " + player.getName(), e);
            } catch (IllegalStateException threadError) {
                // Folia: wrong thread to touch this entity during disable.
                plugin.getLogger().warning("Could not save " + player.getName()
                        + " on disable (Folia threading). Relying on quit-save instead.");
            }
        }
    }

    // ----- core transition --------------------------------------------------

    /**
     * Ensure the player's live inventory represents {@code newGroup}. If it
     * currently represents a different group, save the old group and load the
     * new one. Must be called on the player's owning thread.
     */
    private void ensureGroup(Player player, String newGroup) {
        UUID id = player.getUniqueId();
        String oldGroup = lastGroup.getOrDefault(id, groups.defaultGroup());
        if (oldGroup.equals(newGroup)) {
            // Keep tracking accurate even when nothing changes.
            lastGroup.put(id, newGroup);
            return;
        }
        if (!transitioning.add(id)) {
            plugin.getLogger().warning("Skipping overlapping inventory transition for "
                    + player.getName() + " (" + oldGroup + " -> " + newGroup + ")");
            return;
        }
        try {
            doTransition(player, oldGroup, newGroup);
        } catch (RuntimeException unexpected) {
            failClosed(player, "switching inventories", unexpected);
        } finally {
            transitioning.remove(id);
        }
    }

    private void doTransition(Player player, String oldGroup, String newGroup) {
        UUID id = player.getUniqueId();
        SeparationSettings sep = config.separation();
        SafetySettings safety = config.safety();

        // 1. Save current (old) state. Fail closed on error.
        try {
            PlayerState current = PlayerState.capture(player, oldGroup, sep, plugin.versionString());
            storage.save(id, oldGroup, current, sep, safety);
        } catch (StateStorageException e) {
            failClosed(player, "saving your previous inventory", e);
            return; // do NOT load the target; keep current items
        }

        // 2. Load target state.
        PlayerState target;
        try {
            target = storage.load(id, newGroup);
        } catch (StateStorageException e) {
            failClosed(player, "loading your inventory", e);
            return; // keep current items
        }

        if (target != null) {
            applyState(player, target);
            lastGroup.put(id, newGroup);
            lastLoad.put(id, System.currentTimeMillis());
            debugLog("Switched " + player.getName() + ": " + oldGroup + " -> " + newGroup
                    + " (loaded saved state)");
            return;
        }

        // 3. First entry into an armed group (behaviour is EMPTY or CLONE_CURRENT;
        //    REQUIRE_ADMIN_CHOICE groups never resolve here).
        FirstEntryBehavior behavior = config.firstEntryFor(newGroup);
        switch (behavior) {
            case EMPTY -> {
                PlayerState empty = PlayerState.empty(id, player.getName(), newGroup, sep,
                        plugin.versionString(), player.getWorld().getName());
                applyState(player, empty);
                try {
                    storage.save(id, newGroup, empty, sep, safety);
                } catch (StateStorageException e) {
                    plugin.getLogger().warning("Could not persist initial empty state for "
                            + player.getName() + "/" + newGroup + ": " + e.getMessage());
                }
                lastGroup.put(id, newGroup);
                debugLog("First entry (EMPTY) " + player.getName() + " -> " + newGroup);
            }
            case CLONE_CURRENT -> {
                // Keep the current inventory visible; persist a copy as the new
                // group's starting state. Nothing the player sees changes.
                try {
                    PlayerState clone = PlayerState.capture(player, newGroup, sep, plugin.versionString());
                    storage.save(id, newGroup, clone, sep, safety);
                } catch (StateStorageException e) {
                    plugin.getLogger().warning("Could not clone state for "
                            + player.getName() + "/" + newGroup + ": " + e.getMessage());
                }
                lastGroup.put(id, newGroup);
                debugLog("First entry (CLONE_CURRENT) " + player.getName() + " -> " + newGroup);
            }
            case REQUIRE_ADMIN_CHOICE -> {
                // Should not happen (resolveGroup screens these out), but stay safe.
                lastGroup.put(id, newGroup);
                plugin.getLogger().info("Group " + newGroup
                        + " is not armed (REQUIRE_ADMIN_CHOICE); keeping current inventory for "
                        + player.getName());
            }
        }
    }

    private void saveCurrent(Player player, String group) throws StateStorageException {
        PlayerState current = PlayerState.capture(player, group, config.separation(),
                plugin.versionString());
        storage.save(player.getUniqueId(), group, current, config.separation(), config.safety());
    }

    private void applyState(Player player, PlayerState state) {
        try {
            state.applyTo(player, config.separation());
        } catch (RuntimeException e) {
            // Applying a successfully-loaded state should not normally fail; if it
            // does we log loudly but the player keeps whatever they have.
            plugin.getLogger().log(Level.SEVERE,
                    "Error applying inventory state to " + player.getName()
                            + "; their items were not cleared.", e);
        }
    }

    // ----- fail-closed handling ---------------------------------------------

    private void failClosed(Player player, String action, Throwable error) {
        plugin.getLogger().log(Level.SEVERE,
                "SafeWorldsInventory failed while " + action + " for " + player.getName()
                        + ". The player's current inventory was KEPT (fail-closed).", error);
        try {
            messages.send(player, "switching.error-fail-closed");
        } catch (RuntimeException ignored) {
            // Messaging must never mask the real error.
        }
        if (config.safety().disableSwitchingOnStorageError() && !config.isPanic()) {
            config.setPanic(true);
            plugin.getLogger().severe("Panic mode auto-enabled due to a storage error. "
                    + "Inventory switching is suspended. No data was deleted. "
                    + "Investigate, then run /swi panic to resume.");
            try {
                messages.send(player, "switching.storage-error-disabled");
            } catch (RuntimeException ignored) {
                // ignore
            }
        }
    }

    private void debugLog(String msg) {
        if (config.isDebug()) {
            plugin.getLogger().info("[debug] " + msg);
        }
    }

    // ----- admin restore ----------------------------------------------------

    public enum RestoreOutcome { OK, NO_BACKUP, ERROR }

    /**
     * Restore a saved backup onto an online player. The pre-restore live state is
     * itself saved first (and thus rolled into a backup), so a restore is always
     * reversible. Runs on the player's owning thread.
     */
    public void restore(Player player, String group, String backupId,
                        java.util.function.Consumer<RestoreOutcome> callback) {
        UUID id = player.getUniqueId();
        SeparationSettings sep = config.separation();
        SafetySettings safety = config.safety();
        scheduler.runAtEntity(player, () -> {
            try {
                PlayerState backup = storage.loadBackup(id, group, backupId);
                if (backup == null) {
                    callback.accept(RestoreOutcome.NO_BACKUP);
                    return;
                }
                // 1. Snapshot the current live state (rolls the old file to backup).
                storage.save(id, group, PlayerState.capture(player, group, sep, plugin.versionString()),
                        sep, safety);
                // 2. Apply the requested backup.
                backup.applyTo(player, sep);
                // 3. Persist the restored state (captured live, so the empty-guard passes).
                storage.save(id, group, PlayerState.capture(player, group, sep, plugin.versionString()),
                        sep, safety);
                lastGroup.put(id, group);
                lastLoad.put(id, System.currentTimeMillis());
                callback.accept(RestoreOutcome.OK);
            } catch (Exception e) {
                plugin.getLogger().log(Level.SEVERE, "Restore failed for " + player.getName(), e);
                callback.accept(RestoreOutcome.ERROR);
            }
        }, () -> callback.accept(RestoreOutcome.ERROR));
    }

    // ----- accessors for debug/status ---------------------------------------

    public String currentGroupOf(Player player) {
        return lastGroup.getOrDefault(player.getUniqueId(), resolveGroup(player.getWorld()));
    }

    public long lastLoadTime(UUID id) {
        return lastLoad.getOrDefault(id, 0L);
    }

    public void forget(UUID id) {
        lastGroup.remove(id);
        lastLoad.remove(id);
    }
}
