package dev.center2055.safeworldsinventory.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AtomicFilesTest {

    @TempDir
    Path dir;

    @Test
    void createsFoldersAndReplacesWithoutLeftovers() throws IOException {
        Path file = dir.resolve("a/b/state.yml");
        AtomicFiles.writeString(file, "one");
        AtomicFiles.writeString(file, "zwei ✦");
        assertEquals("zwei ✦", Files.readString(file));
        try (Stream<Path> files = Files.list(file.getParent())) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void aFailedWriteLeavesNothingBehind() throws IOException {
        Path target = dir.resolve("taken");
        Files.createDirectories(target.resolve("not-empty"));
        assertThrows(IOException.class, () -> AtomicFiles.writeString(target, "x"));
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(1, files.count());
        }
    }
}
