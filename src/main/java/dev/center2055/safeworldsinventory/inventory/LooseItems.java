package dev.center2055.safeworldsinventory.inventory;

import org.bukkit.entity.Player;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Items a player holds outside of their inventory slots: on the cursor or in a crafting grid. They
 * survive a teleport, so without this they could be carried from one group into another.
 */
final class LooseItems {

    private LooseItems() {
    }

    /**
     * Close any open window and move loose items into the inventory.
     *
     * @return what did not fit
     */
    static List<ItemStack> tuckAway(Player player) {
        List<ItemStack> loose = new ArrayList<>();
        ItemStack cursor = player.getItemOnCursor();
        if (!cursor.getType().isAir()) {
            loose.add(cursor.clone());
            player.setItemOnCursor(null);
        }
        Inventory top = player.getOpenInventory().getTopInventory();
        if (top instanceof CraftingInventory grid) {
            for (ItemStack item : grid.getMatrix()) {
                if (item != null && !item.getType().isAir()) {
                    loose.add(item.clone());
                }
            }
            grid.setMatrix(new ItemStack[grid.getMatrix().length]);
        }
        player.closeInventory();
        if (loose.isEmpty()) {
            return loose;
        }
        return new ArrayList<>(player.getInventory().addItem(loose.toArray(new ItemStack[0])).values());
    }

    /** Hand items back that did not fit, dropping what still does not. */
    static void giveBack(Player player, List<ItemStack> items) {
        for (ItemStack rest : player.getInventory().addItem(items.toArray(new ItemStack[0])).values()) {
            player.getWorld().dropItem(player.getLocation(), rest);
        }
    }
}
