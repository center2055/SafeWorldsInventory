package dev.center2055.safeworldsinventory.config;

import dev.center2055.safeworldsinventory.group.WorldGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigManagerTest {

    @TempDir
    Path dir;
    private Path file;
    private ConfigManager config;

    @BeforeEach
    void setUp() {
        file = dir.resolve("config.yml");
        config = fresh();
    }

    private ConfigManager fresh() {
        Logger quiet = Logger.getLogger("test");
        quiet.setUseParentHandlers(false);
        return new ConfigManager(file.toFile(),
                () -> ConfigManagerTest.class.getResourceAsStream("/config.yml"), quiet);
    }

    @Test
    void firstStartWritesAPassiveConfig() {
        assertNull(config.load());
        assertTrue(Files.exists(file));
        assertFalse(config.isActive());
        assertTrue(config.worldGroups().isEmpty());
        assertEquals("default", config.defaultGroup());
        assertTrue(config.groups().get("default").protectedGroup());
        assertEquals(FirstEntryBehavior.REQUIRE_ADMIN_CHOICE, config.firstEntryDefault());
    }

    @Test
    void changesSurviveAReloadAndKeepComments() throws IOException {
        config.load();
        config.setEnabled(true);
        config.setWorldGroup("my.world", "creative");
        config.setFirstEntryFor("creative", FirstEntryBehavior.EMPTY);
        ConfigManager again = fresh();
        assertNull(again.load());
        assertTrue(again.isActive());
        assertEquals("creative", again.worldGroups().get("my.world"));
        assertEquals(FirstEntryBehavior.EMPTY, again.firstEntryFor("creative"));
        assertTrue(Files.readString(file).contains("# Master switch"));
        again.setWorldGroup("my.world", null);
        assertTrue(again.worldGroups().isEmpty());
    }

    @Test
    void aBrokenFileOnReloadKeepsTheOldSettings() throws IOException {
        config.load();
        config.setEnabled(true);
        Files.writeString(file, "enabled: true\n\tworld-groups: [");
        assertNotNull(config.load());
        assertTrue(config.isEnabled());
        assertNull(config.brokenReason());
    }

    @Test
    void aBrokenFileOnStartupIsNeverOverwritten() throws IOException {
        String mine = "enabled: true\nworld-groups:\n\tcreative: creative\n";
        Files.writeString(file, mine);
        assertNotNull(config.load());
        assertNotNull(config.brokenReason());
        assertFalse(config.isActive());
        config.setPanic(true);
        assertEquals(mine, Files.readString(file));
        Files.writeString(file, "enabled: true\n");
        assertNull(config.load());
        assertNull(config.brokenReason());
        assertTrue(config.isActive());
    }

    @Test
    void settingsMissingInAnOldFileShowTheirRealDefault() throws IOException {
        Files.writeString(file, "enabled: true\n");
        config.load();
        assertTrue(config.getBoolean("safety.atomic-writes"));
        assertEquals(10, config.getInt("safety.max-backups-per-player-group"));
        assertFalse(config.getBoolean("separate.location"));
    }

    @Test
    void groupRules() {
        config.load();
        WorldGroupService groups = new WorldGroupService(config);
        assertEquals(WorldGroupService.CreateResult.CREATED, groups.createGroup("creative"));
        assertEquals(WorldGroupService.CreateResult.EXISTS, groups.createGroup("creative"));
        assertEquals(WorldGroupService.CreateResult.CONFLICT, groups.createGroup("Creative"));
        assertEquals(WorldGroupService.CreateResult.INVALID, groups.createGroup("a/b"));
        groups.assignWorld("flat", "creative");
        assertTrue(groups.isIsolated("flat"));
        assertEquals(WorldGroupService.DeleteResult.IN_USE, groups.deleteGroupDefinition("creative"));
        assertEquals(WorldGroupService.DeleteResult.PROTECTED, groups.deleteGroupDefinition("default"));
        groups.assignWorld("flat", "default");
        assertFalse(groups.isIsolated("flat"));
        assertEquals(WorldGroupService.DeleteResult.DELETED, groups.deleteGroupDefinition("creative"));
        assertEquals(WorldGroupService.DeleteResult.NOT_FOUND, groups.deleteGroupDefinition("creative"));
    }
}
