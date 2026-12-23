package dev.center2055.safeworldsinventory.backup;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.util.AtomicFiles;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Stream;

/**
 * Creates full, timestamped backups of the plugin's data folder.
 *
 * <p>Backups are copies placed under {@code plugins/SafeWorldsInventory/backups/full/<ts>/}.
 * The existing {@code backups/} directory is skipped while copying so backups
 * never nest inside one another. Nothing is ever deleted by this service.
 */
public final class BackupService {

    private static final DateTimeFormatter TS =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault());

    private final SafeWorldsInventoryPlugin plugin;

    public BackupService(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
    }

    private Path fullBackupsDir() {
        return plugin.getDataFolder().toPath().resolve("backups").resolve("full");
    }

    /**
     * Copy the whole data folder (config, messages, player data) into a new
     * timestamped backup directory.
     *
     * @return the path of the created backup directory
     * @throws IOException if the copy fails (partial copies are left in place but
     *                     the source data is never modified)
     */
    public synchronized Path createFullBackup() throws IOException {
        Path source = plugin.getDataFolder().toPath();
        Path backupsRoot = source.resolve("backups");
        Path dest = fullBackupsDir().resolve(timestampDir());
        Files.createDirectories(dest);

        List<Path> files;
        try (Stream<Path> walk = Files.walk(source)) {
            files = walk.toList();
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        try {
            files.forEach(path -> {
                // Skip the backups tree (it would nest) and files that are being written right now.
                if (path.startsWith(backupsRoot)
                        || path.getFileName().toString().contains(AtomicFiles.TEMP_MARKER)) {
                    return;
                }
                Path rel = source.relativize(path);
                if (rel.toString().isEmpty()) {
                    return;
                }
                Path out = dest.resolve(rel.toString());
                try {
                    if (Files.isDirectory(path)) {
                        Files.createDirectories(out);
                    } else {
                        Files.createDirectories(out.getParent());
                        Files.copy(path, out, StandardCopyOption.COPY_ATTRIBUTES);
                    }
                } catch (NoSuchFileException gone) {
                    // Rotated away since the folder was listed; nothing left to back up.
                } catch (IOException e) {
                    throw new UncheckedCopy(e);
                }
            });
        } catch (UncheckedCopy e) {
            throw e.cause;
        }
        return dest;
    }

    private String timestampDir() {
        Path dir = fullBackupsDir();
        String base = TS.format(Instant.now());
        Path candidate = dir.resolve(base);
        if (!Files.exists(candidate)) {
            return base;
        }
        return base + "-" + Long.toHexString(System.nanoTime() & 0xffff);
    }

    private static final class UncheckedCopy extends RuntimeException {
        final IOException cause;

        UncheckedCopy(IOException cause) {
            super(cause);
            this.cause = cause;
        }
    }
}
