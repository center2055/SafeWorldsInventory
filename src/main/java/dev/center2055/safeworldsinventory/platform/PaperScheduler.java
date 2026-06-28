package dev.center2055.safeworldsinventory.platform;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

/**
 * {@link PlatformScheduler} backed by the classic single-threaded Bukkit
 * scheduler. Used on Paper (and any non-Folia server).
 */
public final class PaperScheduler implements PlatformScheduler {

    private final Plugin plugin;

    public PaperScheduler(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean isFolia() {
        return false;
    }

    @Override
    public void runGlobal(Runnable task) {
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    @Override
    public void runGlobalLater(Runnable task, long delayTicks) {
        Bukkit.getScheduler().runTaskLater(plugin, task, Math.max(1L, delayTicks));
    }

    @Override
    public void runAtEntity(Entity entity, Runnable task, Runnable retired) {
        // On Paper everything entity-related happens on the main thread.
        runGlobal(() -> {
            if (entity != null && !entity.isValid() && retired != null) {
                retired.run();
                return;
            }
            task.run();
        });
    }

    @Override
    public void runAtEntityLater(Entity entity, Runnable task, Runnable retired, long delayTicks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (entity != null && !entity.isValid() && retired != null) {
                retired.run();
                return;
            }
            task.run();
        }, Math.max(1L, delayTicks));
    }

    @Override
    public void runAtLocation(Location location, Runnable task) {
        runGlobal(task);
    }

    @Override
    public void runAsync(Runnable task) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
    }

    @Override
    public void runAsyncLater(Runnable task, long delayTicks) {
        Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, task, Math.max(1L, delayTicks));
    }
}
