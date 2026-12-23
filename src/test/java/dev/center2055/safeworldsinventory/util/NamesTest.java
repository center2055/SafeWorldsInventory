package dev.center2055.safeworldsinventory.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NamesTest {

    @Test
    void onlyPlainNamesAreValid() {
        assertTrue(Names.isValid("Creative_2-b"));
        for (String bad : new String[]{null, "", "a b", "../x", "a.b", "ä", "x".repeat(49)}) {
            assertFalse(Names.isValid(bad), String.valueOf(bad));
        }
    }

    @Test
    void groupsThatWouldShareAFileConflict() {
        assertEquals("Creative", Names.conflict("creative", List.of("default", "Creative")));
        assertEquals("my group", Names.conflict("my_group", List.of("my group")));
        assertNull(Names.conflict("creative", List.of("creative", "minigames")));
    }

    @Test
    void ownGroupNameIsAlwaysValidAndFree() {
        assertEquals("creative", Names.groupForWorld("creative", "default", List.of("default")));
        assertEquals("my_world_a", Names.groupForWorld("my.world:a", "default", List.of("default")));
        assertEquals("default-2", Names.groupForWorld("default", "default", List.of("default")));
        assertEquals("Arena-3", Names.groupForWorld("Arena", "default", List.of("arena", "arena-2")));
        assertTrue(Names.isValid(Names.groupForWorld("w".repeat(200), "default", List.of())));
    }
}
