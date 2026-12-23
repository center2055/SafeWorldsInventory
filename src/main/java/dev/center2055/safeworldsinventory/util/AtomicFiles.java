package dev.center2055.safeworldsinventory.util;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/**
 * Helpers for crash-safe, atomic file writes.
 *
 * <p>The contract everywhere in this plugin: never truncate a real file in
 * place. We always write to a sibling temporary file, flush it fully, then
 * atomically move it over the destination. If the JVM dies mid-write the
 * original file is left untouched and the temp file is simply discarded.
 */
public final class AtomicFiles {

    /** Appears in the name of every temporary file, so backups can skip them. */
    public static final String TEMP_MARKER = ".tmp-";

    private AtomicFiles() {
    }

    /**
     * Atomically write {@code content} to {@code target}.
     *
     * @param target  final destination path
     * @param content UTF-8 text to write
     * @throws IOException if writing or moving fails (the original file, if any,
     *                     is left intact)
     */
    public static void writeString(Path target, String content) throws IOException {
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        // Temp file lives in the same directory so the move stays on one filesystem.
        Path tmp = (parent != null ? parent : Path.of("."))
                .resolve(target.getFileName().toString() + TEMP_MARKER + Long.toHexString(System.nanoTime()));
        try {
            try (FileChannel out = FileChannel.open(tmp, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                ByteBuffer bytes = ByteBuffer.wrap(content.getBytes(StandardCharsets.UTF_8));
                while (bytes.hasRemaining()) {
                    out.write(bytes);
                }
                // Without this a power cut right after the move could leave an empty file behind.
                out.force(true);
            }
            try {
                Files.move(tmp, target,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException atomicUnsupported) {
                // Some filesystems (rare) cannot do atomic moves; fall back to a
                // best-effort replace. This is still far safer than truncating.
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            // If the move succeeded the temp file is already gone; this just cleans
            // up after a failed write so we never leave orphaned .tmp files.
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // Not fatal.
            }
        }
    }
}
