package dev.center2055.safeworldsinventory.command;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import dev.center2055.safeworldsinventory.config.FirstEntryBehavior;
import dev.center2055.safeworldsinventory.world.WorldManagementService;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static dev.center2055.safeworldsinventory.config.MessageManager.p;

/** The single {@code /swi} command and all subcommands. */
public final class AdminCommand implements CommandExecutor, TabCompleter {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    /** Subcommand to the permission it needs. */
    private static final Map<String, String> SUBCOMMANDS = new LinkedHashMap<>();

    static {
        SUBCOMMANDS.put("gui", Permissions.GUI);
        SUBCOMMANDS.put("status", Permissions.GUI);
        SUBCOMMANDS.put("enable", Permissions.SETTINGS);
        SUBCOMMANDS.put("disable", Permissions.SETTINGS);
        SUBCOMMANDS.put("panic", Permissions.PANIC);
        SUBCOMMANDS.put("reload", Permissions.SETTINGS);
        SUBCOMMANDS.put("backup", Permissions.SETTINGS);
        SUBCOMMANDS.put("worlds", Permissions.WORLDS);
        SUBCOMMANDS.put("tp", Permissions.WORLDS);
        SUBCOMMANDS.put("createworld", Permissions.CREATE_WORLD);
        SUBCOMMANDS.put("deleteworld", Permissions.DELETE_WORLD);
        SUBCOMMANDS.put("isolate", Permissions.ISOLATE);
        SUBCOMMANDS.put("unisolate", Permissions.ISOLATE);
        SUBCOMMANDS.put("group", Permissions.GROUPS);
        SUBCOMMANDS.put("restore", Permissions.RESTORE);
        SUBCOMMANDS.put("debug", Permissions.DEBUG);
    }

    private final SafeWorldsInventoryPlugin plugin;

    public AdminCommand(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "gui" : args[0].toLowerCase(Locale.ROOT);
        String permission = SUBCOMMANDS.get(sub);
        if (permission == null) {
            tell(sender, "general.unknown-subcommand");
            return true;
        }
        if (!sender.hasPermission(permission)) {
            tell(sender, "general.no-permission");
            return true;
        }
        String broken = plugin.configManager().brokenReason();
        if (broken != null && !sub.equals("reload")) {
            tell(sender, "general.config-broken", p("error", broken));
            return true;
        }
        switch (sub) {
            case "gui" -> openGui(sender);
            case "status" -> status(sender);
            case "enable" -> plugin.actions().enable(sender, () -> {
            });
            case "disable" -> plugin.actions().disable(sender);
            case "panic" -> plugin.actions().togglePanic(sender);
            case "reload" -> plugin.actions().reload(sender);
            case "backup" -> plugin.actions().backup(sender);
            case "worlds" -> worlds(sender);
            case "tp" -> teleport(sender, args);
            case "createworld" -> createWorld(sender, args);
            case "deleteworld" -> deleteWorld(sender, args);
            case "isolate" -> isolate(sender, args);
            case "unisolate" -> unisolate(sender, args);
            case "group" -> group(sender, args);
            case "restore" -> restore(sender, args);
            case "debug" -> debug(sender, args);
            default -> throw new IllegalStateException(sub);
        }
        return true;
    }

    private void tell(CommandSender to, String key) {
        plugin.messages().send(to, key);
    }

    private void tell(CommandSender to, String key, Map<String, String> values) {
        plugin.messages().send(to, key, values);
    }

    // ----- subcommands ------------------------------------------------------

    private void openGui(CommandSender sender) {
        if (sender instanceof Player player) {
            plugin.guis().openMain(player);
        } else {
            tell(sender, "general.players-only");
        }
    }

    private void status(CommandSender sender) {
        String defaultGroup = plugin.worldGroups().defaultGroup();
        long isolated = Bukkit.getWorlds().stream()
                .filter(w -> !plugin.switchService().resolveGroup(w.getName()).equals(defaultGroup)).count();
        tell(sender, "status.header");
        tell(sender, "status.enabled", p("value", plugin.configManager().isEnabled() ? "&aYES" : "&cNO"));
        tell(sender, "status.panic", p("value", plugin.configManager().isPanic() ? "&4YES" : "&aNO"));
        tell(sender, "status.platform", p("platform",
                plugin.platform().platformName() + " " + Bukkit.getMinecraftVersion()));
        tell(sender, "status.loaded-worlds", p("count", String.valueOf(Bukkit.getWorlds().size())));
        tell(sender, "status.isolated-worlds", p("count", String.valueOf(isolated)));
        tell(sender, "status.groups", p("count", String.valueOf(plugin.worldGroups().groupNames().size())));
        tell(sender, "status.default-group", p("group", defaultGroup));
        tell(sender, "status.online-players", p("count", String.valueOf(Bukkit.getOnlinePlayers().size())));
    }

    private void worlds(CommandSender sender) {
        tell(sender, "worlds.header");
        for (World w : Bukkit.getWorlds()) {
            boolean isolated = plugin.worldGroups().isIsolated(w.getName());
            tell(sender, "worlds.line", Map.of(
                    "world", w.getName(),
                    "environment", w.getEnvironment().name(),
                    "group", plugin.worldGroups().groupForWorld(w.getName()),
                    "players", String.valueOf(w.getPlayerCount()),
                    "isolated", isolated ? plugin.messages().raw("worlds.isolated-tag") : ""));
        }
    }

    private void teleport(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            tell(sender, "general.players-only");
        } else if (args.length < 2) {
            tell(sender, "worlds.tp-usage");
        } else {
            plugin.worldManagement().teleportToSpawn(player, args[1], ok ->
                    tell(sender, ok ? "worlds.teleported" : "worlds.not-found", p("world", args[1])));
        }
    }

    private void createWorld(CommandSender sender, String[] args) {
        if (args.length < 4) {
            tell(sender, "createworld.usage");
            return;
        }
        World.Environment environment = WorldManagementService.parseEnvironment(args[2]);
        boolean voidWorld = args[3].equalsIgnoreCase("void");
        WorldType type = voidWorld ? WorldType.FLAT : WorldManagementService.parseType(args[3]);
        if (environment == null || environment == World.Environment.CUSTOM) {
            tell(sender, "createworld.invalid-environment");
        } else if (type == null) {
            tell(sender, "createworld.invalid-type");
        } else {
            plugin.actions().createWorld(sender, args[1], environment, type, voidWorld, () -> {
            });
        }
    }

    private void deleteWorld(CommandSender sender, String[] args) {
        if (args.length < 2) {
            tell(sender, "deleteworld.usage");
        } else if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
            tell(sender, "deleteworld.confirm-prompt", p("world", args[1]));
            tell(sender, "deleteworld.confirm-needed", p("world", args[1]));
        } else {
            plugin.actions().deleteWorld(sender, args[1], () -> {
            });
        }
    }

    private void isolate(CommandSender sender, String[] args) {
        if (args.length < 3) {
            tell(sender, "isolate.usage");
        } else if (args[2].equals(plugin.worldGroups().defaultGroup())) {
            plugin.actions().unisolate(sender, args[1]);
        } else {
            switch (args.length < 4 ? "" : args[3].toLowerCase(Locale.ROOT)) {
                case "empty" -> isolate(sender, args[1], args[2], FirstEntryBehavior.EMPTY);
                case "clone" -> isolate(sender, args[1], args[2], FirstEntryBehavior.CLONE_CURRENT);
                case "--confirm" -> isolate(sender, args[1], args[2], null);
                default -> tell(sender, "isolate.confirm-needed", p("world", args[1], "group", args[2]));
            }
        }
    }

    private void isolate(CommandSender sender, String world, String group, FirstEntryBehavior behavior) {
        plugin.actions().isolate(sender, world, group, behavior, () -> {
        });
    }

    private void unisolate(CommandSender sender, String[] args) {
        if (args.length < 2) {
            tell(sender, "isolate.unisolate-usage");
        } else {
            plugin.actions().unisolate(sender, args[1]);
        }
    }

    private void group(CommandSender sender, String[] args) {
        String action = args.length < 3 ? "" : args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "create" -> plugin.actions().createGroup(sender, args[2]);
            case "delete" -> plugin.actions().deleteGroup(sender, args[2]);
            case "unassign" -> plugin.actions().unisolate(sender, args[2]);
            case "assign" -> {
                if (args.length < 4) {
                    tell(sender, "group.usage");
                } else if (args[3].equals(plugin.worldGroups().defaultGroup())) {
                    plugin.actions().unisolate(sender, args[2]);
                } else {
                    plugin.actions().isolate(sender, args[2], args[3], null, () -> {
                    });
                }
            }
            default -> tell(sender, "group.usage");
        }
    }

    private void restore(CommandSender sender, String[] args) {
        if (args.length < 3) {
            tell(sender, "restore.usage");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            tell(sender, "restore.player-not-found", p("player", args[1]));
            return;
        }
        String player = target.getName();
        String group = args[2];
        if (args.length == 3) {
            List<String> ids = plugin.storage().listBackups(target.getUniqueId(), group);
            tell(sender, ids.isEmpty() ? "restore.none" : "restore.list",
                    p("player", player, "group", group, "ids", String.join("&7, &f", ids)));
            return;
        }
        String id = args[3];
        if (args.length < 5 || !args[4].equalsIgnoreCase("confirm")) {
            tell(sender, "restore.confirm", p("player", player, "group", group, "id", id));
            return;
        }
        plugin.switchService().restore(target, group, id, outcome -> tell(sender, switch (outcome) {
            case LIVE -> "restore.done";
            case STORED -> "restore.stored";
            case NO_BACKUP -> "restore.no-backup";
            case ERROR -> "restore.failed";
        }, p("id", id, "player", player, "group", group)));
    }

    private void debug(CommandSender sender, String[] args) {
        if (args.length < 2) {
            tell(sender, "debug.usage");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            tell(sender, "debug.player-offline", p("player", args[1]));
            return;
        }
        plugin.platform().scheduler().runAtEntity(target, () -> {
            UUID id = target.getUniqueId();
            String world = target.getWorld().getName();
            String live = plugin.switchService().liveGroupOf(target);
            tell(sender, "debug.header", p("player", target.getName()));
            tell(sender, "debug.world", p("world", world));
            tell(sender, "debug.world-group", p("group", plugin.switchService().resolveGroup(world)));
            tell(sender, "debug.group", p("group", live));
            tell(sender, "debug.has-data", p("value",
                    plugin.storage().hasState(id, live) ? "&aYES" : "&cNO"));
            tell(sender, "debug.last-save", p("value", formatTime(plugin.storage().lastSaveTime(id, live))));
            tell(sender, "debug.last-load", p("value", formatTime(plugin.switchService().lastLoadTime(id))));
        }, () -> tell(sender, "debug.player-offline", p("player", args[1])));
    }

    private static String formatTime(long millis) {
        return millis <= 0 ? "never" : TIME.format(Instant.ofEpochMilli(millis));
    }

    // ----- tab completion ---------------------------------------------------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return matching(args[0], SUBCOMMANDS.entrySet().stream()
                    .filter(e -> sender.hasPermission(e.getValue())).map(Map.Entry::getKey).toList());
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String permission = SUBCOMMANDS.get(sub);
        if (permission == null || !sender.hasPermission(permission)) {
            return List.of();
        }
        String typed = args[args.length - 1];
        return matching(typed, switch (sub + args.length) {
            case "deleteworld2", "tp2", "isolate2" -> worldNames();
            case "unisolate2" -> plugin.configManager().worldGroups().keySet();
            case "deleteworld3" -> List.of("confirm");
            case "isolate3" -> plugin.worldGroups().groupNames();
            case "isolate4" -> List.of("empty", "clone");
            case "createworld3" -> List.of("NORMAL", "NETHER", "THE_END");
            case "createworld4" -> List.of("NORMAL", "FLAT", "LARGE_BIOMES", "AMPLIFIED", "VOID");
            case "group2" -> List.of("create", "delete", "assign", "unassign");
            case "group3" -> switch (args[1].toLowerCase(Locale.ROOT)) {
                case "assign" -> worldNames();
                case "unassign" -> plugin.configManager().worldGroups().keySet();
                case "delete" -> plugin.worldGroups().groupNames();
                default -> List.of();
            };
            case "group4" -> args[1].equalsIgnoreCase("assign") ? plugin.worldGroups().groupNames() : List.of();
            case "restore2", "debug2" -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            case "restore3" -> plugin.worldGroups().groupNames();
            case "restore4" -> {
                Player target = Bukkit.getPlayerExact(args[1]);
                yield target == null ? List.of() : plugin.storage().listBackups(target.getUniqueId(), args[2]);
            }
            case "restore5" -> List.of("confirm");
            default -> List.of();
        });
    }

    private static List<String> worldNames() {
        return Bukkit.getWorlds().stream().map(World::getName).toList();
    }

    private static List<String> matching(String typed, Collection<String> values) {
        String lower = typed.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String v : values) {
            if (v.toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.add(v);
            }
        }
        return out;
    }
}
