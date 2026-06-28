package dev.center2055.safeworldsinventory.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.List;
import java.util.function.Consumer;

/** A reusable green-confirm / red-cancel screen. */
public final class ConfirmGui extends AbstractGui {

    private static final int SLOT_CONFIRM = 11;
    private static final int SLOT_INFO = 13;
    private static final int SLOT_CANCEL = 15;

    private final Consumer<Player> onConfirm;
    private final Consumer<Player> onCancel;

    public ConfirmGui(GuiManager guis, String legacyTitle, List<String> info,
                      Consumer<Player> onConfirm, Consumer<Player> onCancel) {
        super(legacyTitle, 3);
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;

        set(SLOT_CONFIRM, item(Material.GREEN_WOOL, "&a&lCONFIRM",
                "&7Click to proceed."));
        set(SLOT_INFO, item(Material.PAPER, "&eDetails", info));
        set(SLOT_CANCEL, item(Material.RED_WOOL, "&c&lCANCEL",
                "&7Click to go back. Nothing happens."));
        fillEmpty();
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        Player player = (Player) event.getWhoClicked();
        if (event.getSlot() == SLOT_CONFIRM) {
            if (onConfirm != null) {
                onConfirm.accept(player);
            }
        } else if (event.getSlot() == SLOT_CANCEL) {
            if (onCancel != null) {
                onCancel.accept(player);
            }
        }
    }
}
