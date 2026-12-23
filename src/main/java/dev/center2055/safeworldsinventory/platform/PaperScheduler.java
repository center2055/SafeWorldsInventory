package dev.center2055.safeworldsinventory.platform;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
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
    public void runAtEntity(Entity entity, Runnable task, Runnable retired) {
        // On Paper everything entity-related happens on the main thread.
        runGlobal(() -> (isGone(entity) ? retired : task).run());
    }

    @Override
    public void runAtEntityLater(Entity entity, Runnable task, Runnable retired, long delayTicks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> (isGone(entity) ? retired : task).run(),
                Math.max(1L, delayTicks));
    }

    /** isValid() is false for dead players, who are very much still here. */
    private static boolean isGone(Entity entity) {
        return entity instanceof Player player ? !player.isOnline() : !entity.isValid();
    }

    @Override
    public void runAtLocation(Location location, Runnable task) {
        runGlobal(task);
    }

    @Override
    public void runAsync(Runnable task) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
    }
}
