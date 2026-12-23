package dev.center2055.safeworldsinventory.platform;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

/**
 * {@link PlatformScheduler} backed by Folia's regionized schedulers.
 *
 * <p>The Folia scheduler classes
 * ({@code GlobalRegionScheduler}, {@code RegionScheduler},
 * {@code EntityScheduler}, {@code AsyncScheduler}) ship inside the Paper API
 * jar, so this class compiles against paper-api unchanged. It is only ever
 * instantiated when the server is actually Folia (see {@link PlatformAdapter}),
 * because calling these schedulers on a non-Folia server throws.
 */
public final class FoliaScheduler implements PlatformScheduler {

    private final Plugin plugin;

    public FoliaScheduler(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean isFolia() {
        return true;
    }

    @Override
    public void runGlobal(Runnable task) {
        Bukkit.getGlobalRegionScheduler().execute(plugin, task);
    }

    @Override
    public void runAtEntity(Entity entity, Runnable task, Runnable retired) {
        if (Bukkit.isOwnedByCurrentRegion(entity)) {
            task.run();
        } else if (entity.getScheduler().run(plugin, t -> task.run(), retired) == null) {
            retired.run(); // already gone, in which case the scheduler does not call it
        }
    }

    @Override
    public void runAtEntityLater(Entity entity, Runnable task, Runnable retired, long delayTicks) {
        if (entity.getScheduler().runDelayed(plugin, t -> task.run(), retired, Math.max(1L, delayTicks)) == null) {
            retired.run();
        }
    }

    @Override
    public void runAtLocation(Location location, Runnable task) {
        Bukkit.getRegionScheduler().execute(plugin, location, task);
    }

    @Override
    public void runAsync(Runnable task) {
        Bukkit.getAsyncScheduler().runNow(plugin, t -> task.run());
    }
}
