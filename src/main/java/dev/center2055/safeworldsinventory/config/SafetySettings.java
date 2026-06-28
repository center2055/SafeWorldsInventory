package dev.center2055.safeworldsinventory.config;

import org.bukkit.configuration.ConfigurationSection;

/** Immutable snapshot of the {@code safety:} config section. */
public record SafetySettings(
        boolean backupBeforeEnable,
        boolean backupBeforeWorldDelete,
        boolean backupBeforeGroupChange,
        boolean atomicWrites,
        int maxBackupsPerPlayerGroup,
        boolean refuseSuspiciousEmptyOverwrite,
        boolean disableSwitchingOnStorageError,
        boolean keepDataOnUnisolate,
        boolean keepDataOnGroupDelete,
        boolean requireGuiConfirmation
) {

    public static SafetySettings from(ConfigurationSection s) {
        if (s == null) {
            return new SafetySettings(true, true, true, true, 10,
                    true, true, true, true, true);
        }
        return new SafetySettings(
                s.getBoolean("backup-before-enable", true),
                s.getBoolean("backup-before-world-delete", true),
                s.getBoolean("backup-before-group-change", true),
                s.getBoolean("atomic-writes", true),
                Math.max(0, s.getInt("max-backups-per-player-group", 10)),
                s.getBoolean("refuse-suspicious-empty-overwrite", true),
                s.getBoolean("disable-switching-on-storage-error", true),
                s.getBoolean("keep-data-on-unisolate", true),
                s.getBoolean("keep-data-on-group-delete", true),
                s.getBoolean("require-gui-confirmation", true)
        );
    }
}
