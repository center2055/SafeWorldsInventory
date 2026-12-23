package dev.center2055.safeworldsinventory;

import dev.center2055.safeworldsinventory.backup.BackupService;
import dev.center2055.safeworldsinventory.command.AdminActions;
import dev.center2055.safeworldsinventory.command.AdminCommand;
import dev.center2055.safeworldsinventory.config.ConfigManager;
import dev.center2055.safeworldsinventory.config.MessageManager;
import dev.center2055.safeworldsinventory.gui.ChatInputManager;
import dev.center2055.safeworldsinventory.gui.GuiManager;
import dev.center2055.safeworldsinventory.group.WorldGroupService;
import dev.center2055.safeworldsinventory.inventory.InventorySwitchService;
import dev.center2055.safeworldsinventory.listener.FoliaWorldWatcher;
import dev.center2055.safeworldsinventory.listener.InventorySwitchListener;
import dev.center2055.safeworldsinventory.platform.PlatformAdapter;
import dev.center2055.safeworldsinventory.state.PlayerStateStorage;
import dev.center2055.safeworldsinventory.world.WorldManagementService;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

/**
 * SafeWorldsInventory entry point.
 *
 * <p>Wiring only: this class constructs the services, registers listeners and
 * the command, and reloads plugin-created worlds. With the default config
 * ({@code enabled: false}) every listener short-circuits, so simply installing
 * the plugin changes nothing on the server.
 */
public final class SafeWorldsInventoryPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private MessageManager messages;
    private PlatformAdapter platform;
    private WorldGroupService worldGroups;
    private PlayerStateStorage storage;
    private BackupService backups;
    private WorldManagementService worldManagement;
    private InventorySwitchService switchService;
    private AdminActions actions;
    private GuiManager guis;
    private ChatInputManager chatInput;
    private String versionString;

    @Override
    public void onEnable() {
        this.versionString = getPluginMeta().getVersion();

        // Configuration + messages (write defaults on first run).
        this.configManager = new ConfigManager(new File(getDataFolder(), "config.yml"),
                () -> getResource("config.yml"), getLogger());
        this.configManager.load();
        this.messages = new MessageManager(this);
        this.messages.load();

        // Platform + services.
        this.platform = new PlatformAdapter(this);
        this.worldGroups = new WorldGroupService(configManager);
        this.storage = new PlayerStateStorage(this);
        this.backups = new BackupService(this);
        this.worldManagement = new WorldManagementService(this, configManager, platform.scheduler(), backups,
                worldGroups);
        this.switchService = new InventorySwitchService(this, configManager, messages, worldGroups,
                storage, platform.scheduler());
        this.actions = new AdminActions(this);
        this.guis = new GuiManager(this);
        this.chatInput = new ChatInputManager(this);

        // Listeners.
        Bukkit.getPluginManager().registerEvents(new InventorySwitchListener(switchService), this);
        if (platform.isFolia()) {
            Bukkit.getPluginManager().registerEvents(new FoliaWorldWatcher(this, switchService), this);
        }
        Bukkit.getPluginManager().registerEvents(guis, this);
        Bukkit.getPluginManager().registerEvents(chatInput, this);

        // Command.
        AdminCommand admin = new AdminCommand(this);
        PluginCommand command = getCommand("swi");
        if (command != null) {
            command.setExecutor(admin);
            command.setTabCompleter(admin);
        } else {
            getLogger().severe("Command 'swi' is missing from plugin.yml; commands disabled.");
        }

        // Re-load any worlds this plugin created previously (on the global thread).
        platform.scheduler().runGlobal(worldManagement::loadRecordedWorlds);

        // Players are only online here after a /reload.
        switchService.syncAllOnline();

        getLogger().info("SafeWorldsInventory " + versionString + " enabled on "
                + platform.platformName() + ".");
        if (configManager.brokenReason() != null) {
            getLogger().severe("config.yml could not be read, so the plugin stays passive and will not change the "
                    + "file. Fix it, then run /swi reload.");
        } else if (configManager.isEnabled()) {
            getLogger().info("Inventory separation is ENABLED"
                    + (configManager.isPanic() ? " but PANIC mode is active (passive)." : "."));
        } else {
            getLogger().info("Inventory separation is DISABLED. The plugin is passive and changes nothing. "
                    + "Use /swi to configure.");
        }
    }

    @Override
    public void onDisable() {
        if (switchService != null) {
            try {
                switchService.saveAllOnline();
            } catch (RuntimeException e) {
                getLogger().warning("Error while saving players on disable: " + e.getMessage());
            }
        }
        if (chatInput != null) {
            chatInput.clear();
        }
        getLogger().info("SafeWorldsInventory disabled.");
    }

    // ----- accessors --------------------------------------------------------

    public ConfigManager configManager() {
        return configManager;
    }

    public MessageManager messages() {
        return messages;
    }

    public PlatformAdapter platform() {
        return platform;
    }

    public WorldGroupService worldGroups() {
        return worldGroups;
    }

    public PlayerStateStorage storage() {
        return storage;
    }

    public BackupService backups() {
        return backups;
    }

    public WorldManagementService worldManagement() {
        return worldManagement;
    }

    public InventorySwitchService switchService() {
        return switchService;
    }

    public AdminActions actions() {
        return actions;
    }

    public GuiManager guis() {
        return guis;
    }

    public ChatInputManager chatInput() {
        return chatInput;
    }

    public String versionString() {
        return versionString;
    }
}
