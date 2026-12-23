package dev.center2055.safeworldsinventory.state;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.SafetySettings;
import dev.center2055.safeworldsinventory.config.SeparationSettings;
import dev.center2055.safeworldsinventory.util.AtomicFiles;
import dev.center2055.safeworldsinventory.util.Names;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Reads and writes {@link PlayerState} YAML files under
 * {@code plugins/SafeWorldsInventory/data/players/<uuid>/}.
 *
 * <p>Layout:
 * <pre>
 *   data/players/&lt;uuid&gt;/groups/&lt;group&gt;.yml         live state per group
 *   data/players/&lt;uuid&gt;/backups/&lt;group&gt;/&lt;ts&gt;.yml   rolling backups
 * </pre>
 *
 * <p>Every write is atomic (temp file + atomic move). The previous file content
 * is rolled into a timestamped backup before being replaced, so a player's
 * recent states are always recoverable. Nothing here ever deletes a group's
 * live file automatically.
 */
public final class PlayerStateStorage {

    private static final DateTimeFormatter TS =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneId.systemDefault());

    private final SafeWorldsInventoryPlugin plugin;
    private final File playersDir;

    public PlayerStateStorage(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
        this.playersDir = new File(plugin.getDataFolder(), "data/players");
    }

    private File playerDir(UUID uuid) {
        return new File(playersDir, uuid.toString());
    }

    private File groupFile(UUID uuid, String group) {
        return new File(playerDir(uuid), "groups/" + Names.fileKey(group) + ".yml");
    }

    private File backupDir(UUID uuid, String group) {
        return new File(playerDir(uuid), "backups/" + Names.fileKey(group));
    }

    public boolean hasState(UUID uuid, String group) {
        return groupFile(uuid, group).isFile();
    }

    /**
     * Load the saved state for a group, or {@code null} if none exists.
     *
     * @throws StateStorageException if the file exists but cannot be parsed
     *                               (corrupt data) &mdash; callers must fail closed.
     */
    public PlayerState load(UUID uuid, String group) throws StateStorageException {
        File f = groupFile(uuid, group);
        return f.isFile() ? read(f) : null;
    }

    private static PlayerState read(File f) throws StateStorageException {
        try {
            return parse(Files.readString(f.toPath(), StandardCharsets.UTF_8));
        } catch (IOException | StateStorageException e) {
            throw new StateStorageException("Corrupt or unreadable state file: " + f, e);
        }
    }

    /** An empty or incomplete file is damaged data, not "no data": treating it as such would wipe it. */
    public static PlayerState parse(String text) throws StateStorageException {
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text);
            return PlayerState.read(yaml);
        } catch (InvalidConfigurationException | RuntimeException e) {
            throw new StateStorageException("Not a readable player state: " + e.getMessage(), e);
        }
    }

    /**
     * Atomically save a player's state for a group. Rolls the previous file into
     * a timestamped backup first and refuses suspicious empty overwrites.
     *
     * @throws StateStorageException if writing fails (the existing file, if any,
     *                               is left intact)
     */
    public void save(UUID uuid, String group, PlayerState state,
                     SeparationSettings separation, SafetySettings safety)
            throws StateStorageException {
        File target = groupFile(uuid, group);

        // Guard against wiping real saved data with a synthetic empty state.
        if (safety.refuseSuspiciousEmptyOverwrite()
                && !state.fromLivePlayer()
                && state.isItemsEmpty()
                && target.isFile() && target.length() > 0) {
            PlayerState existing = tryLoadQuiet(uuid, group);
            if (existing != null && !existing.isItemsEmpty()) {
                throw new StateStorageException(
                        "Refusing to overwrite non-empty saved data with a synthetic empty state for "
                                + uuid + "/" + group);
            }
        }

        try {
            Files.createDirectories(target.getParentFile().toPath());
        } catch (IOException e) {
            throw new StateStorageException("Could not create storage directory for " + uuid, e);
        }

        // Roll the existing file into a backup before replacing it.
        if (target.isFile() && target.length() > 0) {
            rollBackup(uuid, group, target, safety);
        }

        YamlConfiguration yaml = new YamlConfiguration();
        state.write(yaml);
        String text = yaml.saveToString();

        try {
            if (safety.atomicWrites()) {
                AtomicFiles.writeString(target.toPath(), text);
            } else {
                Files.writeString(target.toPath(), text, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new StateStorageException("Failed to write state file: " + target, e);
        }
    }

    private PlayerState tryLoadQuiet(UUID uuid, String group) {
        try {
            return load(uuid, group);
        } catch (StateStorageException e) {
            return null;
        }
    }

    private void rollBackup(UUID uuid, String group, File current, SafetySettings safety) {
        try {
            File dir = backupDir(uuid, group);
            Files.createDirectories(dir.toPath());
            String id = timestampId(dir);
            File backup = new File(dir, id + ".yml");
            // Copy (not move) so the live file is never momentarily absent.
            Files.copy(current.toPath(), backup.toPath());
            rotateBackups(dir, safety.maxBackupsPerPlayerGroup());
        } catch (IOException e) {
            // A failed backup must not block the (atomic) primary save, but we log it.
            plugin.getLogger().warning("Could not roll backup for " + uuid + "/" + group
                    + ": " + e.getMessage());
        }
    }

    private void rotateBackups(File dir, int max) {
        if (max <= 0) {
            return;
        }
        File[] files = dir.listFiles((d, n) -> n.endsWith(".yml"));
        if (files == null || files.length <= max) {
            return;
        }
        List<File> sorted = new ArrayList<>(Arrays.asList(files));
        // Oldest first by name (timestamp-sortable).
        sorted.sort(Comparator.comparing(File::getName));
        int toRemove = sorted.size() - max;
        for (int i = 0; i < toRemove; i++) {
            File old = sorted.get(i);
            if (!old.delete()) {
                plugin.getLogger().warning("Could not prune old backup: " + old);
            }
        }
    }

    public List<String> listBackups(UUID uuid, String group) {
        File dir = backupDir(uuid, group);
        File[] files = dir.listFiles((d, n) -> n.endsWith(".yml"));
        List<String> ids = new ArrayList<>();
        if (files != null) {
            for (File f : files) {
                String n = f.getName();
                ids.add(n.substring(0, n.length() - ".yml".length()));
            }
            ids.sort(Comparator.reverseOrder()); // newest first
        }
        return ids;
    }

    /** The raw content of a backup, or null if there is none with that id. */
    public String readBackup(UUID uuid, String group, String backupId) throws StateStorageException {
        File f = new File(backupDir(uuid, group), Names.fileKey(backupId) + ".yml");
        try {
            return f.isFile() ? Files.readString(f.toPath(), StandardCharsets.UTF_8) : null;
        } catch (IOException e) {
            throw new StateStorageException("Unreadable backup file: " + f, e);
        }
    }

    /** Replace a group's saved state with the content of a backup. The replaced state is backed up. */
    public void replace(UUID uuid, String group, String text, SafetySettings safety) throws StateStorageException {
        File target = groupFile(uuid, group);
        if (target.isFile()) {
            rollBackup(uuid, group, target, safety);
        }
        try {
            AtomicFiles.writeString(target.toPath(), text);
        } catch (IOException e) {
            throw new StateStorageException("Failed to write state file: " + target, e);
        }
    }

    /** Last modified time of the live group file, or 0 if none. */
    public long lastSaveTime(UUID uuid, String group) {
        File f = groupFile(uuid, group);
        return f.isFile() ? f.lastModified() : 0L;
    }

    /** Count how many players have saved data for the given group. */
    public int countPlayersWithGroup(String group) {
        File[] players = playersDir.listFiles(File::isDirectory);
        if (players == null) {
            return 0;
        }
        String g = Names.fileKey(group);
        int n = 0;
        for (File p : players) {
            File gf = new File(p, "groups/" + g + ".yml");
            if (gf.isFile() && gf.length() > 0) {
                n++;
            }
        }
        return n;
    }

    private static String timestampId(File dir) {
        String base = TS.format(Instant.now());
        File candidate = new File(dir, base + ".yml");
        if (!candidate.exists()) {
            return base;
        }
        // Extremely unlikely collision within the same millisecond.
        return base + "-" + Long.toHexString(System.nanoTime() & 0xffff);
    }
}
