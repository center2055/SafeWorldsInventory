package dev.center2055.safeworldsinventory.command;

/** Permission nodes, as declared in plugin.yml. */
public final class Permissions {

    /** Needed for {@code /swi} itself and to look at the GUI. */
    public static final String GUI = "safeworldsinventory.gui";
    public static final String WORLDS = "safeworldsinventory.worlds";
    public static final String CREATE_WORLD = "safeworldsinventory.createworld";
    public static final String DELETE_WORLD = "safeworldsinventory.deleteworld";
    public static final String GROUPS = "safeworldsinventory.groups";
    public static final String ISOLATE = "safeworldsinventory.isolate";
    public static final String RESTORE = "safeworldsinventory.restore";
    public static final String PANIC = "safeworldsinventory.panic";
    public static final String DEBUG = "safeworldsinventory.debug";
    /** Switching separation on and off, all settings, reload and full backups. */
    public static final String SETTINGS = "safeworldsinventory.settings";

    private Permissions() {
    }
}
