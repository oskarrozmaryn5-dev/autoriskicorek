package pl.anarchia.core;

import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;

public final class Gui implements InventoryHolder {
    private final Inventory inv;
    private final Map<Integer, String> actions = new HashMap<>();

    public Gui(int size, String title) {
        this.inv = Bukkit.createInventory(this, size, Msg.c(title));
    }

    public void set(int slot, ItemStack item, String action) {
        inv.setItem(slot, item);
        if (action != null) actions.put(slot, action);
    }

    public Map<Integer, String> actions() {
        return actions;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
