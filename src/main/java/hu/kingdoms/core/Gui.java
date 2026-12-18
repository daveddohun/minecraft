package hu.kingdoms.core;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

public class Gui implements InventoryHolder {
    public final String type;
    public Inventory inv;
    public int page;
    public String data;
    public final Map<Integer, String> slots = new HashMap<>();

    public Gui(String type) { this.type = type; }

    @Override
    public Inventory getInventory() { return inv; }
}
