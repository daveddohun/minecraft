package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.*;

public class Shop implements Listener, CommandExecutor {
    private final KC pl;
    private final YamlConfiguration cfg;
    private final Map<Material, double[]> prices = new HashMap<>();
    private final List<String> cats = new ArrayList<>();

    public Shop(KC pl) {
        this.pl = pl;
        cfg = YamlConfiguration.loadConfiguration(new File(pl.getDataFolder(), "shop.yml"));
        ConfigurationSection cs = cfg.getConfigurationSection("categories");
        if (cs == null) return;
        for (String key : cs.getKeys(false)) {
            cats.add(key);
            ConfigurationSection items = cs.getConfigurationSection(key + ".items");
            if (items == null) continue;
            for (String m : items.getKeys(false)) {
                Material mat = Material.matchMaterial(m);
                if (mat == null) { pl.getLogger().warning("Ismeretlen shop item: " + m); continue; }
                prices.put(mat, new double[]{items.getDouble(m + ".buy", -1), items.getDouble(m + ".sell", -1)});
            }
        }
    }

    private ItemStack filler() { return Util.item(Material.GRAY_STAINED_GLASS_PANE, " "); }

    public void openMenu(Player p) {
        int n = cats.size();
        int rows = (Math.max(n, 1) - 1) / 7 + 3;
        Gui g = new Gui("shop-menu");
        g.inv = Bukkit.createInventory(g, rows * 9, Util.comp("&6&lBolt"));
        for (int i = 0; i < rows * 9; i++) g.inv.setItem(i, filler());
        for (int i = 0; i < n; i++) {
            int slot = 10 + i + (i / 7) * 2;
            String key = cats.get(i);
            Material icon = Material.matchMaterial(cfg.getString("categories." + key + ".icon", "CHEST"));
            g.inv.setItem(slot, Util.item(icon == null ? Material.CHEST : icon, cfg.getString("categories." + key + ".name", key), "&7Kattints a megnyitáshoz"));
            g.slots.put(slot, "cat:" + key);
        }
        p.openInventory(g.inv);
    }

    private void openCat(Player p, String key, int page) {
        ConfigurationSection items = cfg.getConfigurationSection("categories." + key + ".items");
        List<String> keys = items == null ? new ArrayList<>() : new ArrayList<>(items.getKeys(false));
        int pages = Math.max(1, (keys.size() + 44) / 45);
        page = Math.max(0, Math.min(page, pages - 1));
        Gui g = new Gui("shop-cat");
        g.data = key;
        g.page = page;
        g.inv = Bukkit.createInventory(g, 54, Util.comp(cfg.getString("categories." + key + ".name", key) + " &8(" + (page + 1) + "/" + pages + ")"));
        for (int i = 0; i < 45; i++) {
            int idx = page * 45 + i;
            if (idx >= keys.size()) break;
            Material mat = Material.matchMaterial(keys.get(idx));
            double[] pr = prices.get(mat);
            if (mat == null || pr == null) continue;
            List<String> lore = new ArrayList<>();
            lore.add(pr[0] > 0 ? "&7Vétel: &a" + Util.money(pr[0]) + " &8(bal klikk, shift = 64)" : "&8Nem megvásárolható");
            lore.add(pr[1] > 0 ? "&7Eladás: &6" + Util.money(pr[1]) + " &8(jobb klikk, shift = mind)" : "&8Nem eladható");
            g.inv.setItem(i, Util.item(mat, "&f" + Util.nice(mat), lore.toArray(new String[0])));
            g.slots.put(i, "item:" + mat.name());
        }
        for (int i = 45; i < 54; i++) g.inv.setItem(i, filler());
        if (page > 0) { g.inv.setItem(45, Util.item(Material.ARROW, "&e◀ Előző")); g.slots.put(45, "nav:prev"); }
        g.inv.setItem(49, Util.item(Material.BARRIER, "&cVissza a menübe")); g.slots.put(49, "nav:menu");
        if (page < pages - 1) { g.inv.setItem(53, Util.item(Material.ARROW, "&eKövetkező ▶")); g.slots.put(53, "nav:next"); }
        p.openInventory(g.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Gui g) || !g.type.startsWith("shop")) return;
        e.setCancelled(true);
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getInventory()) return;
        Player p = (Player) e.getWhoClicked();
        String v = g.slots.get(e.getSlot());
        if (v == null) return;
        if (v.startsWith("cat:")) openCat(p, v.substring(4), 0);
        else if (v.equals("nav:menu")) openMenu(p);
        else if (v.equals("nav:prev")) openCat(p, g.data, g.page - 1);
        else if (v.equals("nav:next")) openCat(p, g.data, g.page + 1);
        else if (v.startsWith("item:")) {
            Material mat = Material.matchMaterial(v.substring(5));
            ClickType t = e.getClick();
            if (t == ClickType.LEFT) buy(p, mat, 1);
            else if (t == ClickType.SHIFT_LEFT) buy(p, mat, 64);
            else if (t == ClickType.RIGHT) sell(p, mat, 1);
            else if (t == ClickType.SHIFT_RIGHT) sell(p, mat, -1);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Gui g && g.type.startsWith("shop")) e.setCancelled(true);
    }

    private void buy(Player p, Material mat, int qty) {
        double[] pr = prices.get(mat);
        if (pr == null || pr[0] <= 0) { Util.err(p, "Ez nem megvásárolható."); return; }
        double cost = pr[0] * qty;
        if (!pl.eco.take(p.getUniqueId(), cost)) { Util.err(p, "Nincs elég pénzed (" + Util.money(cost) + ")."); return; }
        int left = qty;
        while (left > 0) {
            int n = Math.min(left, mat.getMaxStackSize());
            for (ItemStack rest : p.getInventory().addItem(new ItemStack(mat, n)).values())
                p.getWorld().dropItemNaturally(p.getLocation(), rest);
            left -= n;
        }
        Util.send(p, "&aVettél &f" + qty + "x " + Util.nice(mat) + " &7(&c-" + Util.money(cost) + "&7)");
    }

    private int count(Player p, Material mat) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.getType() == mat && !it.hasItemMeta()) n += it.getAmount();
        return n;
    }

    private void sell(Player p, Material mat, int qty) {
        double[] pr = prices.get(mat);
        if (pr == null || pr[1] <= 0) { Util.err(p, "Ez nem adható el."); return; }
        int have = count(p, mat);
        int n = qty < 0 ? have : Math.min(qty, have);
        if (n <= 0) { Util.err(p, "Nincs nálad ilyen tárgy."); return; }
        removePlain(p, mat, n);
        double gain = pr[1] * n;
        pl.eco.add(p.getUniqueId(), gain);
        Util.send(p, "&aEladtál &f" + n + "x " + Util.nice(mat) + " &7(&a+" + Util.money(gain) + "&7)");
    }

    private void removePlain(Player p, Material mat, int n) {
        ItemStack[] c = p.getInventory().getStorageContents();
        for (int i = 0; i < c.length && n > 0; i++) {
            ItemStack it = c[i];
            if (it == null || it.getType() != mat || it.hasItemMeta()) continue;
            int take = Math.min(n, it.getAmount());
            it.setAmount(it.getAmount() - take);
            if (it.getAmount() <= 0) c[i] = null;
            n -= take;
        }
        p.getInventory().setStorageContents(c);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { Util.err(s, "Csak játékos."); return true; }
        if (c.getName().equalsIgnoreCase("shop")) { openMenu(p); return true; }
        if (a.length > 0 && a[0].equalsIgnoreCase("all")) {
            double total = 0;
            int items = 0;
            ItemStack[] cont = p.getInventory().getStorageContents();
            for (int i = 0; i < cont.length; i++) {
                ItemStack it = cont[i];
                if (it == null || it.hasItemMeta()) continue;
                double[] pr = prices.get(it.getType());
                if (pr == null || pr[1] <= 0) continue;
                total += pr[1] * it.getAmount();
                items += it.getAmount();
                cont[i] = null;
            }
            if (items == 0) { Util.err(p, "Nincs eladható tárgyad."); return true; }
            p.getInventory().setStorageContents(cont);
            pl.eco.add(p.getUniqueId(), total);
            Util.send(p, "&aEladtál &f" + items + " &atárgyat &7(&a+" + Util.money(total) + "&7)");
        } else {
            ItemStack h = p.getInventory().getItemInMainHand();
            if (h.getType() == Material.AIR) { Util.err(p, "Nincs semmi a kezedben."); return true; }
            sell(p, h.getType(), -1);
        }
        return true;
    }
}
