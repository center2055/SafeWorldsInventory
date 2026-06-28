package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** Common scaffolding for all GUIs: title, sizing, and item building. */
public abstract class AbstractGui implements Gui {

    protected final Inventory inventory;

    protected AbstractGui(String legacyTitle, int rows) {
        Component title = Text.name(legacyTitle);
        this.inventory = Bukkit.createInventory(this, Math.max(9, Math.min(54, rows * 9)), title);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    protected void set(int slot, ItemStack item) {
        if (slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, item);
        }
    }

    protected ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.name(name));
            if (lore != null && !lore.isEmpty()) {
                meta.lore(Text.lore(lore));
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    protected ItemStack item(Material material, String name, String... lore) {
        return item(material, name, List.of(lore));
    }

    /** A neutral filler pane to frame the menu. */
    protected ItemStack filler() {
        return item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
    }

    protected void fillEmpty() {
        ItemStack f = filler();
        for (int i = 0; i < inventory.getSize(); i++) {
            if (inventory.getItem(i) == null) {
                inventory.setItem(i, f);
            }
        }
    }
}
