package dev.center2055.safeworldsinventory.world;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.backup.BackupService;
import dev.center2055.safeworldsinventory.config.ConfigManager;
import dev.center2055.safeworldsinventory.config.WorldManagementSettings;
import dev.center2055.safeworldsinventory.group.WorldGroupService;
import dev.center2055.safeworldsinventory.platform.PlatformScheduler;
import dev.center2055.safeworldsinventory.util.AtomicFiles;
import dev.center2055.safeworldsinventory.util.Names;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Creates and deletes worlds using only Bukkit/Paper APIs. Folia cannot create or unload worlds
 * while it is running, so both are refused there.
 *
 * <p>Created worlds are recorded in {@code data/worlds/worlds.yml} so they can be
 * re-loaded on the next startup. Created worlds are NEVER isolated automatically.
 * Deleting a world only removes its world folder &mdash; never any inventory data.
 */
public final class WorldManagementService {

    private final SafeWorldsInventoryPlugin plugin;
    private final ConfigManager config;
    private final PlatformScheduler scheduler;
    private final BackupService backupService;
    private final WorldGroupService groups;
    private final File worldsFile;

    public WorldManagementService(SafeWorldsInventoryPlugin plugin, ConfigManager config,
                                  PlatformScheduler scheduler, BackupService backupService,
                                  WorldGroupService groups) {
        this.plugin = plugin;
        this.config = config;
        this.scheduler = scheduler;
        this.backupService = backupService;
        this.groups = groups;
        this.worldsFile = new File(plugin.getDataFolder(), "data/worlds/worlds.yml");
    }

    /** Whether this server can create and delete worlds at runtime. */
    public boolean isSupported() {
        return !scheduler.isFolia();
    }

    /** Teleport a player to a world's spawn and report whether it worked. */
    public void teleportToSpawn(Player player, String worldName, Consumer<Boolean> callback) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            callback.accept(false);
            return;
        }
        Location spawn = world.getSpawnLocation();
        scheduler.runAtEntity(player, () -> player.teleportAsync(spawn).thenAccept(callback),
                () -> callback.accept(false));
    }

    public enum CreateResult {
        OK, FOLIA_UNSUPPORTED, DISABLED, INVALID_NAME, EXISTS, INVALID_ENVIRONMENT, INVALID_TYPE, FAILED
    }

    public enum DeleteResult {
        OK, DISABLED, NOT_LOADED, PROTECTED, DEFAULT_WORLD, PLAYERS_INSIDE, UNLOAD_FAILED,
        DELETE_FAILED, FOLIA_UNSUPPORTED
    }

    public record CreateOutcome(CreateResult result, String detail) {
    }

    public record DeleteOutcome(DeleteResult result, String detail) {
    }

    // ----- validation helpers ----------------------------------------------

    /** True if a world by this name is loaded or already exists on disk. */
    public boolean existsOnDiskOrLoaded(String name) {
        if (Bukkit.getWorld(name) != null || new File(Bukkit.getWorldContainer(), name).exists()) {
            return true;
        }
        // Since 26.1 every world lives inside the main world's folder.
        File main = new File(Bukkit.getWorldContainer(), Bukkit.getWorlds().get(0).getName());
        return new File(main, "dimensions/minecraft/" + name.toLowerCase(Locale.ROOT)).exists();
    }

    public static World.Environment parseEnvironment(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return World.Environment.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static WorldType parseType(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return WorldType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ----- create -----------------------------------------------------------

    /**
     * Create a world asynchronously on the global/main context. The callback runs
     * once creation finishes (or fails). Worlds are never auto-isolated.
     *
     * @param voidWorld if true a flat empty (void) world with a small glass
     *                  platform at spawn is generated
     */
    public void createWorld(String name, World.Environment environment, WorldType type,
                            boolean voidWorld, Consumer<CreateOutcome> callback) {
        WorldManagementSettings wm = config.worldManagement();
        if (!isSupported()) {
            callback.accept(new CreateOutcome(CreateResult.FOLIA_UNSUPPORTED, name));
            return;
        }
        if (!wm.allowWorldCreate()) {
            callback.accept(new CreateOutcome(CreateResult.DISABLED, "world creation disabled"));
            return;
        }
        if (!Names.isValid(name)) {
            callback.accept(new CreateOutcome(CreateResult.INVALID_NAME, name));
            return;
        }
        if (environment == null) {
            callback.accept(new CreateOutcome(CreateResult.INVALID_ENVIRONMENT, "null"));
            return;
        }
        if (type == null) {
            callback.accept(new CreateOutcome(CreateResult.INVALID_TYPE, "null"));
            return;
        }
        if (existsOnDiskOrLoaded(name)) {
            callback.accept(new CreateOutcome(CreateResult.EXISTS, name));
            return;
        }

        scheduler.runGlobal(() -> {
            try {
                World world = create(name, environment, type, voidWorld);
                if (world == null) {
                    callback.accept(new CreateOutcome(CreateResult.FAILED, "createWorld returned null"));
                    return;
                }
                if (voidWorld) {
                    buildVoidPlatform(world);
                }
                recordWorld(name, environment, type, voidWorld);
                callback.accept(new CreateOutcome(CreateResult.OK, name));
            } catch (Exception e) {
                plugin.getLogger().severe("World creation failed for '" + name + "': " + e);
                callback.accept(new CreateOutcome(CreateResult.FAILED, e.getMessage()));
            }
        });
    }

    private void buildVoidPlatform(World world) {
        Location spawn = new Location(world, 0.5, 65, 0.5);
        scheduler.runAtLocation(spawn, () -> {
            try {
                for (int x = -1; x <= 1; x++) {
                    for (int z = -1; z <= 1; z++) {
                        world.getBlockAt(x, 64, z).setType(Material.GLASS, false);
                    }
                }
                world.setSpawnLocation(0, 65, 0);
            } catch (Exception e) {
                plugin.getLogger().warning("Could not build void platform for "
                        + world.getName() + ": " + e.getMessage());
            }
        });
    }

    // ----- delete -----------------------------------------------------------

    /**
     * Delete a loaded world: check everything, back up plugin data, unload the world, then delete
     * its folder. Saved inventories are never touched. The world's group assignment is removed, so
     * a new world with the same name starts out in the default group like any other.
     */
    public void deleteWorld(String name, Consumer<DeleteOutcome> callback) {
        if (!isSupported()) {
            callback.accept(new DeleteOutcome(DeleteResult.FOLIA_UNSUPPORTED, name));
            return;
        }
        scheduler.runGlobal(() -> {
            DeleteOutcome refused = refuseDelete(name);
            if (refused != null) {
                callback.accept(refused);
                return;
            }
            World world = Bukkit.getWorld(name);
            Path folder = world.getWorldFolder().toPath();
            if (config.safety().backupBeforeWorldDelete()) {
                try {
                    plugin.getLogger().info("Plugin-data backup before world delete: "
                            + backupService.createFullBackup());
                } catch (IOException e) {
                    plugin.getLogger().warning("Pre-delete backup failed (continuing, a world delete does not "
                            + "touch saved inventories): " + e.getMessage());
                }
            }
            if (!Bukkit.unloadWorld(world, true)) {
                callback.accept(new DeleteOutcome(DeleteResult.UNLOAD_FAILED, name));
                return;
            }
            unrecordWorld(name);
            groups.unassignWorld(world.getName());
            // Large worlds take a while; do not stall the server for it.
            scheduler.runAsync(() -> {
                try {
                    deleteDirectory(folder);
                    callback.accept(new DeleteOutcome(DeleteResult.OK, name));
                } catch (IOException e) {
                    plugin.getLogger().severe("World '" + name + "' was unloaded, but its folder " + folder
                            + " could not be deleted completely: " + e);
                    callback.accept(new DeleteOutcome(DeleteResult.DELETE_FAILED, folder.toString()));
                }
            });
        });
    }

    private DeleteOutcome refuseDelete(String name) {
        WorldManagementSettings wm = config.worldManagement();
        if (!wm.allowWorldDelete()) {
            return new DeleteOutcome(DeleteResult.DISABLED, name);
        }
        World world = Bukkit.getWorld(name);
        if (world == null) {
            return new DeleteOutcome(DeleteResult.NOT_LOADED, name);
        }
        if (wm.isProtected(world.getName())) {
            return new DeleteOutcome(DeleteResult.PROTECTED, name);
        }
        if (isDefaultWorld(world) && (wm.refuseDeleteDefaultWorlds() || Bukkit.getWorlds().get(0).equals(world))) {
            return new DeleteOutcome(DeleteResult.DEFAULT_WORLD, name);
        }
        if (wm.refuseDeleteIfPlayersInside() && world.getPlayerCount() > 0) {
            return new DeleteOutcome(DeleteResult.PLAYERS_INSIDE, String.valueOf(world.getPlayerCount()));
        }
        // Never delete a folder that another world lives in.
        Path folder = world.getWorldFolder().toPath().toAbsolutePath().normalize();
        for (World other : Bukkit.getWorlds()) {
            if (!other.equals(world)
                    && other.getWorldFolder().toPath().toAbsolutePath().normalize().startsWith(folder)) {
                return new DeleteOutcome(DeleteResult.DELETE_FAILED,
                        "its folder also contains the world '" + other.getName() + "'");
            }
        }
        return null;
    }

    private boolean isDefaultWorld(World world) {
        // The primary overworld is always index 0; also treat the configured
        // level-name and its standard nether/end as default.
        if (!Bukkit.getWorlds().isEmpty() && Bukkit.getWorlds().get(0).equals(world)) {
            return true;
        }
        String level = Bukkit.getWorlds().isEmpty() ? "world" : Bukkit.getWorlds().get(0).getName();
        return world.getName().equals(level)
                || world.getName().equals(level + "_nether")
                || world.getName().equals(level + "_the_end");
    }

    private static void deleteDirectory(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder())
                    .forEach(p -> {
                        try {
                            Files.delete(p);
                        } catch (IOException e) {
                            throw new RuntimeIo(e);
                        }
                    });
        } catch (RuntimeIo e) {
            throw e.io;
        }
    }

    private static final class RuntimeIo extends RuntimeException {
        final IOException io;

        RuntimeIo(IOException io) {
            this.io = io;
        }
    }

    // ----- worlds.yml persistence ------------------------------------------

    private synchronized void recordWorld(String name, World.Environment env, WorldType type, boolean voidWorld) {
        YamlConfiguration yaml = loadWorldsYaml();
        yaml.set("worlds." + name + ".environment", env.name());
        yaml.set("worlds." + name + ".type", type.name());
        yaml.set("worlds." + name + ".void", voidWorld);
        saveWorldsYaml(yaml);
    }

    private synchronized void unrecordWorld(String name) {
        YamlConfiguration yaml = loadWorldsYaml();
        yaml.set("worlds." + name, null);
        saveWorldsYaml(yaml);
    }

    private YamlConfiguration loadWorldsYaml() {
        if (worldsFile.isFile()) {
            return YamlConfiguration.loadConfiguration(worldsFile);
        }
        return new YamlConfiguration();
    }

    private void saveWorldsYaml(YamlConfiguration yaml) {
        try {
            AtomicFiles.writeString(worldsFile.toPath(), yaml.saveToString());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save worlds.yml: " + e.getMessage());
        }
    }

    /** Load any plugin-created worlds that are not already loaded (startup). */
    public void loadRecordedWorlds() {
        if (!worldsFile.isFile()) {
            return;
        }
        YamlConfiguration yaml = loadWorldsYaml();
        if (!yaml.isConfigurationSection("worlds")) {
            return;
        }
        Set<String> names = yaml.getConfigurationSection("worlds").getKeys(false);
        if (!isSupported()) {
            plugin.getLogger().warning("Folia cannot load additional worlds, so these worlds created by "
                    + "SafeWorldsInventory are not available: " + String.join(", ", names));
            return;
        }
        for (String name : names) {
            if (Bukkit.getWorld(name) != null) {
                continue;
            }
            World.Environment env = parseEnvironment(yaml.getString("worlds." + name + ".environment", "NORMAL"));
            WorldType type = parseType(yaml.getString("worlds." + name + ".type", "NORMAL"));
            if (env == null || type == null || !Names.isValid(name)) {
                plugin.getLogger().warning("Skipping world '" + name + "': invalid entry in " + worldsFile);
                continue;
            }
            if (!existsOnDiskOrLoaded(name)) {
                plugin.getLogger().warning("Skipping world '" + name + "': its folder no longer exists.");
                continue;
            }
            try {
                if (create(name, env, type, yaml.getBoolean("worlds." + name + ".void", false)) != null) {
                    plugin.getLogger().info("Loaded plugin-created world: " + name);
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Could not load world '" + name + "'", e);
            }
        }
    }

    private static World create(String name, World.Environment environment, WorldType type, boolean voidWorld) {
        WorldCreator creator = new WorldCreator(name).environment(environment);
        if (voidWorld) {
            creator.generator(new VoidChunkGenerator()).type(WorldType.FLAT).generateStructures(false);
        } else {
            creator.type(type);
        }
        return creator.createWorld();
    }
}
