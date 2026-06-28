package dev.center2055.safeworldsinventory.command;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.FirstEntryBehavior;
import dev.center2055.safeworldsinventory.config.MessageManager;
import dev.center2055.safeworldsinventory.group.WorldGroupService;
import dev.center2055.safeworldsinventory.inventory.InventorySwitchService;
import dev.center2055.safeworldsinventory.world.WorldManagementService;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The single {@code /swi} command and all subcommands. */
public final class AdminCommand implements CommandExecutor, TabCompleter {

    private static final String P_GUI = "safeworldsinventory.gui";
    private static final String P_WORLDS = "safeworldsinventory.worlds";
    private static final String P_CREATE = "safeworldsinventory.createworld";
    private static final String P_DELETE = "safeworldsinventory.deleteworld";
    private static final String P_GROUPS = "safeworldsinventory.groups";
    private static final String P_ISOLATE = "safeworldsinventory.isolate";
    private static final String P_RESTORE = "safeworldsinventory.restore";
    private static final String P_PANIC = "safeworldsinventory.panic";
    private static final String P_DEBUG = "safeworldsinventory.debug";

    private final SafeWorldsInventoryPlugin plugin;

    public AdminCommand(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            openGui(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "gui" -> openGui(sender);
            case "status" -> status(sender);
            case "panic" -> panic(sender);
            case "reload" -> reload(sender);
            case "backup" -> backup(sender);
            case "worlds" -> worlds(sender);
            case "tp" -> teleport(sender, args);
            case "createworld" -> createWorld(sender, args);
            case "deleteworld" -> deleteWorld(sender, args);
            case "isolate" -> isolate(sender, args);
            case "unisolate" -> unisolate(sender, args);
            case "group" -> group(sender, args);
            case "restore" -> restore(sender, args);
            case "debug" -> debug(sender, args);
            default -> plugin.messages().send(sender, "general.unknown-subcommand");
        }
        return true;
    }

    // ----- subcommands ------------------------------------------------------

    private void openGui(CommandSender sender) {
        if (!has(sender, P_GUI)) {
            return;
        }
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "general.players-only");
            return;
        }
        plugin.guis().openMain(player);
    }

    private void status(CommandSender sender) {
        if (!has(sender, P_GUI)) {
            return;
        }
        int isolated = 0;
        for (World w : Bukkit.getWorlds()) {
            if (!plugin.switchService().resolveGroup(w.getName())
                    .equals(plugin.worldGroups().defaultGroup())) {
                isolated++;
            }
        }
        plugin.messages().send(sender, "status.header");
        plugin.messages().send(sender, "status.enabled",
                MessageManager.p("value", plugin.configManager().isEnabled() ? "&aYES" : "&cNO"));
        plugin.messages().send(sender, "status.panic",
                MessageManager.p("value", plugin.configManager().isPanic() ? "&4YES" : "&aNO"));
        plugin.messages().send(sender, "status.platform",
                MessageManager.p("platform", plugin.platform().platformName()));
        plugin.messages().send(sender, "status.loaded-worlds",
                MessageManager.p("count", String.valueOf(Bukkit.getWorlds().size())));
        plugin.messages().send(sender, "status.isolated-worlds",
                MessageManager.p("count", String.valueOf(isolated)));
        plugin.messages().send(sender, "status.groups",
                MessageManager.p("count", String.valueOf(plugin.worldGroups().groupNames().size())));
        plugin.messages().send(sender, "status.default-group",
                MessageManager.p("group", plugin.worldGroups().defaultGroup()));
        plugin.messages().send(sender, "status.online-players",
                MessageManager.p("count", String.valueOf(Bukkit.getOnlinePlayers().size())));
    }

    private void panic(CommandSender sender) {
        if (!has(sender, P_PANIC)) {
            return;
        }
        boolean now = !plugin.configManager().isPanic();
        plugin.configManager().setPanic(now);
        if (!now) {
            plugin.switchService().initTrackingForOnline();
        }
        plugin.messages().send(sender, now ? "panic.enabled" : "panic.disabled");
        if (now) {
            plugin.getLogger().warning("Panic mode enabled by " + sender.getName()
                    + " - inventory switching suspended. No data deleted.");
        }
    }

    private void reload(CommandSender sender) {
        if (!has(sender, P_GUI)) {
            return;
        }
        plugin.configManager().reload();
        plugin.messages().reload();
        plugin.messages().send(sender, "general.reloaded");
    }

    private void backup(CommandSender sender) {
        if (!has(sender, P_GUI)) {
            return;
        }
        plugin.messages().send(sender, "backup.starting");
        plugin.platform().scheduler().runAsync(() -> {
            try {
                Path path = plugin.backups().createFullBackup();
                plugin.messages().send(sender, "backup.done",
                        MessageManager.p("path", path.toString()));
            } catch (Exception e) {
                plugin.messages().send(sender, "backup.failed",
                        MessageManager.p("error", String.valueOf(e.getMessage())));
            }
        });
    }

    private void worlds(CommandSender sender) {
        if (!has(sender, P_WORLDS)) {
            return;
        }
        plugin.messages().send(sender, "worlds.header");
        for (World w : Bukkit.getWorlds()) {
            String mapped = plugin.worldGroups().groupForWorld(w.getName());
            boolean isolated = plugin.worldGroups().isIsolated(w.getName());
            String isolatedTag = isolated ? plugin.messages().raw("worlds.isolated-tag") : "";
            java.util.Map<String, String> ph = new java.util.HashMap<>();
            ph.put("world", w.getName());
            ph.put("environment", w.getEnvironment().name());
            ph.put("group", mapped);
            ph.put("players", String.valueOf(w.getPlayers().size()));
            ph.put("isolated", isolatedTag);
            plugin.messages().send(sender, "worlds.line", ph);
        }
    }

    private void teleport(CommandSender sender, String[] args) {
        if (!has(sender, P_WORLDS)) {
            return;
        }
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "general.players-only");
            return;
        }
        if (args.length < 2) {
            plugin.messages().send(sender, "worlds.tp-usage");
            return;
        }
        String world = args[1];
        if (plugin.worldManagement().teleportToSpawn(player, world)) {
            plugin.messages().send(sender, "worlds.teleported", MessageManager.p("world", world));
        } else {
            plugin.messages().send(sender, "worlds.not-found", MessageManager.p("world", world));
        }
    }

    private void createWorld(CommandSender sender, String[] args) {
        if (!has(sender, P_CREATE)) {
            return;
        }
        if (args.length < 4) {
            sender.sendMessage(dev.center2055.safeworldsinventory.util.Text.of(
                    "&cUsage: /swi createworld <name> <NORMAL|NETHER|THE_END> <NORMAL|FLAT|LARGE_BIOMES|AMPLIFIED|VOID>"));
            return;
        }
        String name = args[1];
        World.Environment env = WorldManagementService.parseEnvironment(args[2]);
        if (env == null) {
            plugin.messages().send(sender, "createworld.invalid-environment");
            return;
        }
        boolean voidWorld = args[3].equalsIgnoreCase("void");
        WorldType type = voidWorld ? WorldType.FLAT : WorldManagementService.parseType(args[3]);
        if (type == null) {
            plugin.messages().send(sender, "createworld.invalid-type");
            return;
        }
        if (!plugin.worldManagement().isValidName(name)) {
            plugin.messages().send(sender, "createworld.invalid-name");
            return;
        }
        if (plugin.worldManagement().existsOnDiskOrLoaded(name)) {
            plugin.messages().send(sender, "createworld.already-exists",
                    MessageManager.p("world", name));
            return;
        }
        plugin.messages().send(sender, "createworld.creating", MessageManager.p(
                "world", name, "environment", env.name(), "type", voidWorld ? "VOID" : type.name()));
        plugin.worldManagement().createWorld(name, env, type, voidWorld, outcome -> {
            if (outcome.result() == WorldManagementService.CreateResult.OK) {
                plugin.messages().send(sender, "createworld.created", MessageManager.p(
                        "world", name, "group", plugin.worldGroups().defaultGroup()));
            } else {
                plugin.messages().send(sender, "createworld.failed",
                        MessageManager.p("error", outcome.result() + " " + outcome.detail()));
            }
        });
    }

    private void deleteWorld(CommandSender sender, String[] args) {
        if (!has(sender, P_DELETE)) {
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(dev.center2055.safeworldsinventory.util.Text.of(
                    "&cUsage: /swi deleteworld <name> [confirm]"));
            return;
        }
        String name = args[1];
        boolean confirmed = args.length >= 3 && args[2].equalsIgnoreCase("confirm");
        if (!confirmed) {
            plugin.messages().send(sender, "deleteworld.confirm-prompt",
                    MessageManager.p("world", name));
            plugin.messages().send(sender, "deleteworld.confirm-needed",
                    MessageManager.p("world", name));
            return;
        }
        plugin.messages().send(sender, "deleteworld.deleting", MessageManager.p("world", name));
        plugin.worldManagement().deleteWorld(name, outcome -> reportDelete(sender, name, outcome));
    }

    private void reportDelete(CommandSender sender, String name,
                              WorldManagementService.DeleteOutcome outcome) {
        switch (outcome.result()) {
            case OK -> plugin.messages().send(sender, "deleteworld.deleted",
                    MessageManager.p("world", name));
            case PROTECTED -> plugin.messages().send(sender, "deleteworld.protected",
                    MessageManager.p("world", name));
            case DEFAULT_WORLD -> plugin.messages().send(sender, "deleteworld.default-world",
                    MessageManager.p("world", name));
            case PLAYERS_INSIDE -> plugin.messages().send(sender, "deleteworld.players-inside",
                    MessageManager.p("world", name, "count", outcome.detail()));
            case NOT_LOADED -> plugin.messages().send(sender, "deleteworld.not-loaded",
                    MessageManager.p("world", name));
            case DISABLED -> plugin.messages().send(sender, "deleteworld.disabled");
            default -> plugin.messages().send(sender, "deleteworld.failed",
                    MessageManager.p("error", outcome.result() + " " + outcome.detail()));
        }
    }

    private void isolate(CommandSender sender, String[] args) {
        if (!has(sender, P_ISOLATE)) {
            return;
        }
        if (args.length < 3) {
            plugin.messages().send(sender, "isolate.usage");
            return;
        }
        String world = args[1];
        String groupName = args[2];
        boolean confirm = args.length >= 4 && args[3].equalsIgnoreCase("--confirm");
        if (Bukkit.getWorld(world) == null) {
            plugin.messages().send(sender, "isolate.world-not-found",
                    MessageManager.p("world", world));
            return;
        }
        if (groupName.equals(plugin.worldGroups().defaultGroup())) {
            plugin.worldGroups().unassignWorld(world);
            plugin.messages().send(sender, "isolate.reverted", MessageManager.p("world", world));
            return;
        }
        if (!confirm) {
            plugin.messages().send(sender, "isolate.confirm-needed",
                    MessageManager.p("world", world, "group", groupName));
            return;
        }
        applyIsolation(sender, world, groupName);
    }

    private void applyIsolation(CommandSender sender, String world, String groupName) {
        plugin.platform().scheduler().runAsync(() -> {
            if (plugin.configManager().safety().backupBeforeGroupChange()
                    || plugin.configManager().safety().backupBeforeEnable()) {
                try {
                    plugin.backups().createFullBackup();
                } catch (Exception e) {
                    plugin.messages().send(sender, "backup.failed",
                            MessageManager.p("error", String.valueOf(e.getMessage())));
                    return;
                }
            }
            // Arm the group from the CLI with the safe CLONE_CURRENT behaviour if it
            // is still REQUIRE_ADMIN_CHOICE, so switching actually takes effect.
            if (plugin.configManager().firstEntryFor(groupName) == FirstEntryBehavior.REQUIRE_ADMIN_CHOICE) {
                plugin.configManager().setFirstEntryFor(groupName, FirstEntryBehavior.CLONE_CURRENT);
                sender.sendMessage(dev.center2055.safeworldsinventory.util.Text.of(
                        "&7Group '" + groupName + "' armed with first-entry CLONE_CURRENT. "
                                + "Change it in the GUI if you prefer EMPTY."));
            }
            plugin.worldGroups().assignWorld(world, groupName);
            plugin.messages().send(sender, "isolate.done",
                    MessageManager.p("world", world, "group", groupName));
        });
    }

    private void unisolate(CommandSender sender, String[] args) {
        if (!has(sender, P_ISOLATE)) {
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(dev.center2055.safeworldsinventory.util.Text.of(
                    "&cUsage: /swi unisolate <world>"));
            return;
        }
        String world = args[1];
        if (!plugin.worldGroups().isIsolated(world)) {
            plugin.messages().send(sender, "isolate.not-isolated", MessageManager.p("world", world));
            return;
        }
        plugin.worldGroups().unassignWorld(world);
        plugin.messages().send(sender, "isolate.reverted", MessageManager.p("world", world));
    }

    private void group(CommandSender sender, String[] args) {
        if (!has(sender, P_GROUPS)) {
            return;
        }
        if (args.length < 2) {
            plugin.messages().send(sender, "group.usage");
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "create" -> {
                if (args.length < 3) {
                    plugin.messages().send(sender, "group.usage");
                    return;
                }
                boolean created = plugin.worldGroups().createGroup(args[2], args[2]);
                plugin.messages().send(sender, created ? "group.created" : "group.exists",
                        MessageManager.p("group", args[2]));
            }
            case "delete" -> {
                if (args.length < 3) {
                    plugin.messages().send(sender, "group.usage");
                    return;
                }
                WorldGroupService.DeleteResult result =
                        plugin.worldGroups().deleteGroupDefinition(args[2]);
                switch (result) {
                    case DELETED -> plugin.messages().send(sender, "group.deleted-mapping",
                            MessageManager.p("group", args[2]));
                    case PROTECTED -> plugin.messages().send(sender, "group.protected",
                            MessageManager.p("group", args[2]));
                    case IN_USE -> plugin.messages().send(sender, "group.in-use",
                            MessageManager.p("group", args[2], "count",
                                    String.valueOf(plugin.worldGroups().worldsUsingGroup(args[2]))));
                    case NOT_FOUND -> plugin.messages().send(sender, "group.not-found",
                            MessageManager.p("group", args[2]));
                }
            }
            case "assign" -> {
                if (args.length < 4) {
                    plugin.messages().send(sender, "group.usage");
                    return;
                }
                if (Bukkit.getWorld(args[2]) == null) {
                    plugin.messages().send(sender, "isolate.world-not-found",
                            MessageManager.p("world", args[2]));
                    return;
                }
                applyIsolation(sender, args[2], args[3]);
            }
            case "unassign" -> {
                if (args.length < 3) {
                    plugin.messages().send(sender, "group.usage");
                    return;
                }
                plugin.worldGroups().unassignWorld(args[2]);
                plugin.messages().send(sender, "group.unassigned", MessageManager.p("world", args[2]));
            }
            default -> plugin.messages().send(sender, "group.usage");
        }
    }

    private void restore(CommandSender sender, String[] args) {
        if (!has(sender, P_RESTORE)) {
            return;
        }
        if (args.length < 4) {
            plugin.messages().send(sender, "restore.usage");
            return;
        }
        String playerName = args[1];
        String group = args[2];
        String backupId = args[3];
        boolean confirmed = args.length >= 5 && args[4].equalsIgnoreCase("confirm");
        Player target = Bukkit.getPlayerExact(playerName);
        if (target == null) {
            plugin.messages().send(sender, "restore.player-not-found",
                    MessageManager.p("player", playerName));
            return;
        }
        if (!confirmed) {
            plugin.messages().send(sender, "restore.confirm", MessageManager.p("group", group));
            sender.sendMessage(dev.center2055.safeworldsinventory.util.Text.of(
                    "&7Re-run with &fconfirm&7 appended to proceed."));
            return;
        }
        plugin.switchService().restore(target, group, backupId, outcome -> {
            switch (outcome) {
                case OK -> plugin.messages().send(sender, "restore.done", MessageManager.p(
                        "id", backupId, "player", playerName, "group", group));
                case NO_BACKUP -> plugin.messages().send(sender, "restore.no-backup", MessageManager.p(
                        "id", backupId, "player", playerName, "group", group));
                case ERROR -> plugin.messages().send(sender, "restore.failed",
                        MessageManager.p("error", "see console"));
            }
        });
    }

    private void debug(CommandSender sender, String[] args) {
        if (!has(sender, P_DEBUG)) {
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(dev.center2055.safeworldsinventory.util.Text.of(
                    "&cUsage: /swi debug <player>"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            plugin.messages().send(sender, "debug.player-offline",
                    MessageManager.p("player", args[1]));
            return;
        }
        String group = plugin.switchService().currentGroupOf(target);
        boolean hasData = plugin.storage().hasState(target.getUniqueId(), group);
        long lastSave = plugin.storage().lastSaveTime(target.getUniqueId(), group);
        long lastLoad = plugin.switchService().lastLoadTime(target.getUniqueId());

        plugin.messages().send(sender, "debug.header", MessageManager.p("player", target.getName()));
        plugin.messages().send(sender, "debug.world",
                MessageManager.p("world", target.getWorld().getName()));
        plugin.messages().send(sender, "debug.group", MessageManager.p("group", group));
        plugin.messages().send(sender, "debug.has-data",
                MessageManager.p("value", hasData ? "&aYES" : "&cNO"));
        plugin.messages().send(sender, "debug.last-save",
                MessageManager.p("value", formatTime(lastSave)));
        plugin.messages().send(sender, "debug.last-load",
                MessageManager.p("value", formatTime(lastLoad)));
    }

    private static String formatTime(long millis) {
        if (millis <= 0) {
            return "never";
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(millis));
    }

    // ----- helpers ----------------------------------------------------------

    private boolean has(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        plugin.messages().send(sender, "general.no-permission");
        return false;
    }

    // ----- tab completion ---------------------------------------------------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            addIfMatch(out, args[0], "gui", "status", "panic", "reload", "backup", "worlds", "tp",
                    "createworld", "deleteworld", "isolate", "unisolate", "group", "restore", "debug");
            return out;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "deleteworld", "unisolate", "tp" -> {
                if (args.length == 2) {
                    addWorlds(out, args[1]);
                }
            }
            case "isolate" -> {
                if (args.length == 2) {
                    addWorlds(out, args[1]);
                } else if (args.length == 3) {
                    addGroups(out, args[2]);
                } else if (args.length == 4) {
                    addIfMatch(out, args[3], "--confirm");
                }
            }
            case "createworld" -> {
                if (args.length == 3) {
                    addIfMatch(out, args[2], "NORMAL", "NETHER", "THE_END");
                } else if (args.length == 4) {
                    addIfMatch(out, args[3], "NORMAL", "FLAT", "LARGE_BIOMES", "AMPLIFIED", "VOID");
                }
            }
            case "group" -> {
                if (args.length == 2) {
                    addIfMatch(out, args[1], "create", "delete", "assign", "unassign");
                } else if (args.length == 3 && (args[1].equalsIgnoreCase("assign")
                        || args[1].equalsIgnoreCase("unassign"))) {
                    addWorlds(out, args[2]);
                } else if (args.length == 4 && args[1].equalsIgnoreCase("assign")) {
                    addGroups(out, args[3]);
                } else if (args.length == 3 && args[1].equalsIgnoreCase("delete")) {
                    addGroups(out, args[2]);
                }
            }
            case "restore", "debug" -> {
                if (args.length == 2) {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        addIfMatch(out, args[1], p.getName());
                    }
                } else if (sub.equals("restore") && args.length == 3) {
                    addGroups(out, args[2]);
                }
            }
            default -> {
            }
        }
        return out;
    }

    private void addWorlds(List<String> out, String prefix) {
        for (World w : Bukkit.getWorlds()) {
            addIfMatch(out, prefix, w.getName());
        }
    }

    private void addGroups(List<String> out, String prefix) {
        for (String g : plugin.worldGroups().groupNames()) {
            addIfMatch(out, prefix, g);
        }
    }

    private void addIfMatch(List<String> out, String prefix, String... values) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        for (String v : values) {
            if (v.toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.add(v);
            }
        }
    }
}
