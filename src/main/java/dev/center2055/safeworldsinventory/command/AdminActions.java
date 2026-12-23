package dev.center2055.safeworldsinventory.command;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.FirstEntryBehavior;
import dev.center2055.safeworldsinventory.group.WorldGroupService;
import dev.center2055.safeworldsinventory.world.WorldManagementService;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldType;
import org.bukkit.command.CommandSender;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

import static dev.center2055.safeworldsinventory.config.MessageManager.p;

/**
 * Everything an admin can do, shared by the command and the GUI. Callers check permissions; this
 * class reports the outcome to {@code sender}. {@code done} callbacks run whether it worked or not
 * and may run on any thread.
 */
public final class AdminActions {

    private final SafeWorldsInventoryPlugin plugin;

    public AdminActions(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
    }

    private void tell(CommandSender to, String key) {
        plugin.messages().send(to, key);
    }

    private void tell(CommandSender to, String key, Map<String, String> values) {
        plugin.messages().send(to, key, values);
    }

    // ----- on / off ---------------------------------------------------------

    public void enable(CommandSender sender, Runnable done) {
        plugin.platform().scheduler().runAsync(() -> {
            if (!plugin.configManager().safety().backupBeforeEnable() || safetyBackup(sender)) {
                plugin.configManager().setEnabled(true);
                plugin.switchService().syncAllOnline();
                tell(sender, "general.enabled-now");
            }
            done.run();
        });
    }

    public void disable(CommandSender sender) {
        plugin.configManager().setEnabled(false);
        tell(sender, "general.disabled-now");
    }

    public void togglePanic(CommandSender sender) {
        boolean panic = !plugin.configManager().isPanic();
        plugin.configManager().setPanic(panic);
        if (panic) {
            plugin.getLogger().warning("Panic mode enabled by " + sender.getName()
                    + ": inventory switching suspended, no data deleted.");
        } else {
            plugin.switchService().syncAllOnline();
        }
        tell(sender, panic ? "panic.enabled" : "panic.disabled");
    }

    public void reload(CommandSender sender) {
        String problem = plugin.configManager().load();
        plugin.messages().load();
        if (problem != null) {
            tell(sender, "general.reload-failed", p("error", problem));
            return;
        }
        plugin.switchService().syncAllOnline();
        tell(sender, "general.reloaded");
    }

    // ----- backups ----------------------------------------------------------

    public void backup(CommandSender sender) {
        tell(sender, "backup.starting");
        plugin.platform().scheduler().runAsync(() -> {
            try {
                Path path = plugin.backups().createFullBackup();
                tell(sender, "backup.done", p("path", path.toString()));
            } catch (IOException e) {
                tell(sender, "backup.failed", p("error", e.toString()));
            }
        });
    }

    private boolean safetyBackup(CommandSender sender) {
        try {
            Path path = plugin.backups().createFullBackup();
            tell(sender, "backup.safety", p("path", path.toString()));
            return true;
        } catch (IOException e) {
            tell(sender, "backup.failed", p("error", e.toString()));
            return false;
        }
    }

    // ----- isolation --------------------------------------------------------

    /**
     * Map a world to a group and arm it.
     *
     * @param behavior what players find on their first visit, or null to keep the group's current
     *                 choice (CLONE_CURRENT if there is none yet)
     */
    public void isolate(CommandSender sender, String worldName, String group, FirstEntryBehavior behavior,
                        Runnable done) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            tell(sender, "isolate.world-not-found", p("world", worldName));
            done.run();
            return;
        }
        if (reportBadGroupName(sender, group)) {
            done.run();
            return;
        }
        String name = world.getName(); // Bukkit finds worlds regardless of case, the mapping does not
        plugin.platform().scheduler().runAsync(() -> {
            if (!plugin.configManager().safety().backupBeforeGroupChange() || safetyBackup(sender)) {
                FirstEntryBehavior current = plugin.configManager().firstEntryFor(group);
                FirstEntryBehavior chosen = behavior != null ? behavior
                        : current == FirstEntryBehavior.REQUIRE_ADMIN_CHOICE ? FirstEntryBehavior.CLONE_CURRENT
                        : current;
                plugin.worldGroups().assignWorld(name, group);
                plugin.configManager().setFirstEntryFor(group, chosen);
                plugin.switchService().syncAllOnline();
                tell(sender, "isolate.done", p("world", name, "group", group, "behavior", chosen.name()));
                if (chosen == FirstEntryBehavior.REQUIRE_ADMIN_CHOICE) {
                    tell(sender, "isolate.require-admin-choice", p("group", group));
                } else if (!plugin.configManager().isEnabled()) {
                    tell(sender, "isolate.but-disabled");
                }
            }
            done.run();
        });
    }

    /** @return true (after telling the sender why) if a group with this name must not be used */
    public boolean reportBadGroupName(CommandSender sender, String group) {
        switch (plugin.worldGroups().checkName(group)) {
            case INVALID -> tell(sender, "group.invalid-name");
            case CONFLICT -> tell(sender, "group.conflict", p("group", group));
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Return a world to the default group. Also works for worlds that are no longer loaded. */
    public void unisolate(CommandSender sender, String worldName) {
        WorldGroupService groups = plugin.worldGroups();
        String mapped = plugin.configManager().worldGroups().keySet().stream()
                .filter(worldName::equalsIgnoreCase).findFirst().orElse(null);
        if (mapped == null || !groups.isIsolated(mapped)) {
            tell(sender, "isolate.not-isolated", p("world", worldName));
            return;
        }
        groups.unassignWorld(mapped);
        plugin.switchService().syncAllOnline();
        tell(sender, "isolate.reverted", p("world", mapped));
    }

    // ----- groups -----------------------------------------------------------

    public void createGroup(CommandSender sender, String group) {
        switch (plugin.worldGroups().createGroup(group)) {
            case CREATED -> tell(sender, "group.created", p("group", group));
            case EXISTS -> tell(sender, "group.exists", p("group", group));
            case INVALID, CONFLICT -> reportBadGroupName(sender, group);
        }
    }

    public void deleteGroup(CommandSender sender, String group) {
        switch (plugin.worldGroups().deleteGroupDefinition(group)) {
            case DELETED -> tell(sender, "group.deleted-mapping", p("group", group));
            case PROTECTED -> tell(sender, "group.protected", p("group", group));
            case NOT_FOUND -> tell(sender, "group.not-found", p("group", group));
            case IN_USE -> tell(sender, "group.in-use", p("group", group,
                    "count", String.valueOf(plugin.worldGroups().worldsUsingGroup(group))));
        }
    }

    // ----- worlds -----------------------------------------------------------

    public void createWorld(CommandSender sender, String name, World.Environment environment, WorldType type,
                            boolean voidWorld, Runnable done) {
        if (plugin.worldManagement().isSupported()) {
            tell(sender, "createworld.creating", p("world", name, "environment", environment.name(),
                    "type", voidWorld ? "VOID" : type.name()));
        }
        plugin.worldManagement().createWorld(name, environment, type, voidWorld, outcome -> {
            switch (outcome.result()) {
                case OK -> tell(sender, plugin.worldGroups().isIsolated(name)
                                ? "createworld.created-mapped" : "createworld.created",
                        p("world", name, "group", plugin.worldGroups().groupForWorld(name)));
                case FOLIA_UNSUPPORTED -> tell(sender, "createworld.folia");
                case DISABLED -> tell(sender, "createworld.disabled");
                case INVALID_NAME -> tell(sender, "createworld.invalid-name");
                case EXISTS -> tell(sender, "createworld.already-exists", p("world", name));
                case INVALID_ENVIRONMENT -> tell(sender, "createworld.invalid-environment");
                case INVALID_TYPE -> tell(sender, "createworld.invalid-type");
                case FAILED -> tell(sender, "createworld.failed", p("error", outcome.detail()));
            }
            done.run();
        });
    }

    public void deleteWorld(CommandSender sender, String name, Runnable done) {
        if (plugin.worldManagement().isSupported()) {
            tell(sender, "deleteworld.deleting", p("world", name));
        }
        plugin.worldManagement().deleteWorld(name, outcome -> {
            switch (outcome.result()) {
                case OK -> tell(sender, "deleteworld.deleted", p("world", name));
                case FOLIA_UNSUPPORTED -> tell(sender, "deleteworld.folia");
                case DISABLED -> tell(sender, "deleteworld.disabled");
                case PROTECTED -> tell(sender, "deleteworld.protected", p("world", name));
                case DEFAULT_WORLD -> tell(sender, "deleteworld.default-world", p("world", name));
                case NOT_LOADED -> tell(sender, "deleteworld.not-loaded", p("world", name));
                case PLAYERS_INSIDE -> tell(sender, "deleteworld.players-inside",
                        p("world", name, "count", outcome.detail()));
                case UNLOAD_FAILED -> tell(sender, "deleteworld.unload-failed", p("world", name));
                case DELETE_FAILED -> tell(sender, "deleteworld.delete-failed",
                        p("world", name, "folder", outcome.detail()));
            }
            done.run();
        });
    }
}
