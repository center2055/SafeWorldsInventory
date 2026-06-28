package dev.center2055.safeworldsinventory.platform;

import org.bukkit.Location;
import org.bukkit.entity.Entity;

/**
 * Abstraction over Bukkit's global scheduler (Paper) and Folia's regionized
 * schedulers. The rest of the plugin programs against this interface and never
 * calls a scheduler directly, so the same code path is safe on both platforms.
 *
 * <p>Threading rules this interface enforces by construction:
 * <ul>
 *   <li>Anything that reads/writes a player's inventory, health, XP, etc. must
 *       go through {@link #runAtEntity}.</li>
 *   <li>Anything that touches world/chunk/location state must go through
 *       {@link #runAtLocation} (or {@link #runGlobal} for whole-server world
 *       management such as load/unload).</li>
 *   <li>Pure data/disk work that touches no Bukkit state may use
 *       {@link #runAsync}.</li>
 * </ul>
 */
public interface PlatformScheduler {

    /** @return true if this scheduler is backed by Folia's regionized model. */
    boolean isFolia();

    /**
     * Run a task on the global/main context.
     * <p>On Paper: the main server thread. On Folia: the global region thread.
     * Use for whole-server operations such as world load/unload/create.
     */
    void runGlobal(Runnable task);

    /** Run a task on the global/main context after a tick delay. */
    void runGlobalLater(Runnable task, long delayTicks);

    /**
     * Run a task owning the given entity (player). On Folia this is the entity's
     * region thread; the {@code retired} callback runs instead if the entity has
     * been removed (e.g. the player logged off) before the task could execute.
     * On Paper this is just the main thread and {@code retired} is unused.
     */
    void runAtEntity(Entity entity, Runnable task, Runnable retired);

    /** Run a task owning the given entity after a tick delay. */
    void runAtEntityLater(Entity entity, Runnable task, Runnable retired, long delayTicks);

    /**
     * Run a task owning the region that contains the given location.
     * On Paper this is the main thread.
     */
    void runAtLocation(Location location, Runnable task);

    /** Run a task off the server threads entirely (no Bukkit world/entity access). */
    void runAsync(Runnable task);

    /** Run an async task after a tick-equivalent delay. */
    void runAsyncLater(Runnable task, long delayTicks);
}
