package dev.center2055.safeworldsinventory.platform;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.TimeUnit;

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

    private static final long MS_PER_TICK = 50L;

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
    public void runGlobalLater(Runnable task, long delayTicks) {
        Bukkit.getGlobalRegionScheduler().runDelayed(plugin, t -> task.run(), Math.max(1L, delayTicks));
    }

    @Override
    public void runAtEntity(Entity entity, Runnable task, Runnable retired) {
        entity.getScheduler().run(plugin, t -> task.run(), retired);
    }

    @Override
    public void runAtEntityLater(Entity entity, Runnable task, Runnable retired, long delayTicks) {
        entity.getScheduler().runDelayed(plugin, t -> task.run(), retired, Math.max(1L, delayTicks));
    }

    @Override
    public void runAtLocation(Location location, Runnable task) {
        Bukkit.getRegionScheduler().execute(plugin, location, task);
    }

    @Override
    public void runAsync(Runnable task) {
        Bukkit.getAsyncScheduler().runNow(plugin, t -> task.run());
    }

    @Override
    public void runAsyncLater(Runnable task, long delayTicks) {
        Bukkit.getAsyncScheduler().runDelayed(plugin, t -> task.run(),
                Math.max(1L, delayTicks) * MS_PER_TICK, TimeUnit.MILLISECONDS);
    }
}
