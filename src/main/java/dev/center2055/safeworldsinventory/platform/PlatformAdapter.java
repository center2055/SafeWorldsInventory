package dev.center2055.safeworldsinventory.platform;

import org.bukkit.plugin.Plugin;

/**
 * Detects the runtime platform (Paper vs Folia) and hands out the matching
 * {@link PlatformScheduler}. Detection uses a single reflective class lookup at
 * startup -- the only reflection in the plugin, and only because there is no
 * non-reflective way to ask "am I on Folia?".
 */
public final class PlatformAdapter {

    private final boolean folia;
    private final PlatformScheduler scheduler;

    public PlatformAdapter(Plugin plugin) {
        this.folia = detectFolia();
        this.scheduler = folia ? new FoliaScheduler(plugin) : new PaperScheduler(plugin);
    }

    /** @return true if running on a Folia (regionized) server. */
    public boolean isFolia() {
        return folia;
    }

    /** A human-readable platform name for status output. */
    public String platformName() {
        return folia ? "Folia" : "Paper/Bukkit";
    }

    public PlatformScheduler scheduler() {
        return scheduler;
    }

    /**
     * Folia exposes {@code io.papermc.paper.threadedregions.RegionizedServer};
     * a plain Paper server does not. This is the standard, reflection-free-enough
     * way every Folia-aware plugin detects the platform.
     */
    public static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
