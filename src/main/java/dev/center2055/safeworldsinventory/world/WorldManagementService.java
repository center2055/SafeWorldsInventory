package dev.center2055.safeworldsinventory.world;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.backup.BackupService;
import dev.center2055.safeworldsinventory.config.ConfigManager;
import dev.center2055.safeworldsinventory.config.WorldManagementSettings;
import dev.center2055.safeworldsinventory.platform.PlatformScheduler;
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
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Creates and deletes worlds using only Bukkit/Paper APIs. All world operations
 * are scheduled on the global/main context so they are safe on Folia.
 *
 * <p>Created worlds are recorded in {@code data/worlds/worlds.yml} so they can be
 * re-loaded on the next startup. Created worlds are NEVER isolated automatically.
 * Deleting a world only removes its world folder &mdash; never any inventory data.
 */
public final class WorldManagementService {

    private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_-]{1,48}");

    private final SafeWorldsInventoryPlugin plugin;
    private final ConfigManager config;
    private final PlatformScheduler scheduler;
    private final BackupService backupService;
    private final File worldsFile;

    public WorldManagementService(SafeWorldsInventoryPlugin plugin, ConfigManager config,
                                  PlatformScheduler scheduler, BackupService backupService) {
        this.plugin = plugin;
        this.config = config;
        this.scheduler = scheduler;
        this.backupService = backupService;
        this.worldsFile = new File(plugin.getDataFolder(), "data/worlds/worlds.yml");
    }

    /**
     * Teleport a player to a world's spawn, scheduled on the player's owning
     * thread (entity scheduler on Folia / main on Paper). Returns false if the
     * world is not loaded.
     */
    public boolean teleportToSpawn(Player player, String worldName) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return false;
        }
        Location spawn = world.getSpawnLocation();
        scheduler.runAtEntity(player, () -> player.teleportAsync(spawn), () -> {
        });
        return true;
    }

    public enum CreateResult { OK, DISABLED, INVALID_NAME, EXISTS, INVALID_ENVIRONMENT, INVALID_TYPE, FAILED }

    public enum DeleteResult {
        OK, DISABLED, NOT_LOADED, PROTECTED, DEFAULT_WORLD, PLAYERS_INSIDE, UNLOAD_FAILED,
        DELETE_FAILED, FOLIA_UNSUPPORTED
    }

    public record CreateOutcome(CreateResult result, String detail) {
    }

    public record DeleteOutcome(DeleteResult result, String detail) {
    }

    // ----- validation helpers ----------------------------------------------

    public boolean isValidName(String name) {
        if (name == null || !VALID_NAME.matcher(name).matches()) {
            return false;
        }
        // Defence in depth against path traversal.
        return !name.contains("..") && !name.contains("/") && !name.contains("\\")
                && !name.equals(".") && !name.equals("..");
    }

    /** True if a world by this name is loaded or a folder already exists on disk. */
    public boolean existsOnDiskOrLoaded(String name) {
        if (Bukkit.getWorld(name) != null) {
            return true;
        }
        File folder = new File(Bukkit.getWorldContainer(), name);
        return folder.exists();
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
        if (!wm.allowWorldCreate()) {
            callback.accept(new CreateOutcome(CreateResult.DISABLED, "world creation disabled"));
            return;
        }
        if (!isValidName(name)) {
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
                WorldCreator creator = new WorldCreator(name);
                creator.environment(environment);
                if (voidWorld) {
                    creator.generator(new VoidChunkGenerator());
                    creator.type(WorldType.FLAT);
                    creator.generateStructures(false);
                } else {
                    creator.type(type);
                }
                World world = creator.createWorld();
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
     * Delete a loaded world. Performs every safety check, optionally backs up
     * plugin data, unloads the world, then deletes only the world folder.
     * Inventory/group data is never touched.
     */
    public void deleteWorld(String name, Consumer<DeleteOutcome> callback) {
        WorldManagementSettings wm = config.worldManagement();
        if (!wm.allowWorldDelete()) {
            callback.accept(new DeleteOutcome(DeleteResult.DISABLED, "world deletion disabled"));
            return;
        }
        World world = Bukkit.getWorld(name);
        if (world == null) {
            callback.accept(new DeleteOutcome(DeleteResult.NOT_LOADED, name));
            return;
        }
        if (wm.isProtected(name)) {
            callback.accept(new DeleteOutcome(DeleteResult.PROTECTED, name));
            return;
        }
        if (wm.refuseDeleteDefaultWorlds() && isDefaultWorld(world)) {
            callback.accept(new DeleteOutcome(DeleteResult.DEFAULT_WORLD, name));
            return;
        }
        if (wm.refuseDeleteIfPlayersInside() && !world.getPlayers().isEmpty()) {
            callback.accept(new DeleteOutcome(DeleteResult.PLAYERS_INSIDE,
                    String.valueOf(world.getPlayers().size())));
            return;
        }

        // Safety backup of plugin data (cheap; never includes the world files).
        if (config.safety().backupBeforeWorldDelete()) {
            try {
                Path p = backupService.createFullBackup();
                plugin.getLogger().info("Plugin-data backup before world delete: " + p);
            } catch (IOException e) {
                plugin.getLogger().warning("Pre-delete backup failed (continuing): " + e.getMessage());
            }
        }

        File worldFolder = world.getWorldFolder();

        scheduler.runGlobal(() -> {
            try {
                if (config.worldManagement().unloadWorldBeforeDelete()) {
                    boolean unloaded;
                    try {
                        unloaded = Bukkit.unloadWorld(world, true);
                    } catch (UnsupportedOperationException folia) {
                        plugin.getLogger().warning("World unloading is not supported on this platform "
                                + "(Folia). Refusing to delete '" + name + "' to avoid corruption.");
                        callback.accept(new DeleteOutcome(DeleteResult.FOLIA_UNSUPPORTED, name));
                        return;
                    }
                    if (!unloaded) {
                        callback.accept(new DeleteOutcome(DeleteResult.UNLOAD_FAILED, name));
                        return;
                    }
                }
                deleteDirectory(worldFolder.toPath());
                unrecordWorld(name);
                callback.accept(new DeleteOutcome(DeleteResult.OK, name));
            } catch (IOException e) {
                plugin.getLogger().severe("World folder deletion failed for '" + name + "': " + e);
                callback.accept(new DeleteOutcome(DeleteResult.DELETE_FAILED, e.getMessage()));
            }
        });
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
            Files.createDirectories(worldsFile.getParentFile().toPath());
            yaml.save(worldsFile);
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
        for (String name : yaml.getConfigurationSection("worlds").getKeys(false)) {
            if (Bukkit.getWorld(name) != null) {
                continue;
            }
            World.Environment env = parseEnvironment(yaml.getString("worlds." + name + ".environment", "NORMAL"));
            WorldType type = parseType(yaml.getString("worlds." + name + ".type", "NORMAL"));
            boolean voidWorld = yaml.getBoolean("worlds." + name + ".void", false);
            if (env == null || type == null || !isValidName(name) || !existsOnDiskOrLoaded(name)) {
                continue;
            }
            scheduler.runGlobal(() -> {
                try {
                    WorldCreator creator = new WorldCreator(name).environment(env);
                    if (voidWorld) {
                        creator.generator(new VoidChunkGenerator()).type(WorldType.FLAT);
                    } else {
                        creator.type(type);
                    }
                    creator.createWorld();
                    plugin.getLogger().info("Loaded plugin-created world: " + name);
                } catch (Exception e) {
                    plugin.getLogger().warning("Could not load recorded world '" + name + "': " + e.getMessage());
                }
            });
        }
    }
}
