package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.*;

@SuppressWarnings("deprecation")
public class Auction implements Listener, CommandExecutor, TabCompleter {
    private static class Listing {
        String id, sellerName;
        UUID seller;
        double price;
        ItemStack item;
        long expires;
    }

    private final KC pl;
    private final File file;
    private final YamlConfiguration y;
    private final LinkedHashMap<String, Listing> listings = new LinkedHashMap<>();
    private final Map<UUID, List<ItemStack>> returns = new HashMap<>();
    private int next = 1;
    private boolean dirty;

    public Auction(KC pl) {
        this.pl = pl;
        file = new File(pl.getDataFolder(), "auction.yml");
        y = YamlConfiguration.loadConfiguration(file);
        next = y.getInt("next", 1);
        ConfigurationSection ls = y.getConfigurationSection("listings");
        if (ls != null) for (String id : ls.getKeys(false)) {
            try {
                ConfigurationSection c = ls.getConfigurationSection(id);
                Listing li = new Listing();
                li.id = id;
                li.seller = UUID.fromString(c.getString("seller"));
                li.sellerName = c.getString("name", "?");
                li.price = c.getDouble("price");
                li.item = c.getItemStack("item");
                li.expires = c.getLong("expires");
                if (li.item != null) listings.put(id, li);
            } catch (Exception ex) {
                pl.getLogger().warning("Hibás aukciós bejegyzés: " + id);
            }
        }
        ConfigurationSection rs = y.getConfigurationSection("returns");
        if (rs != null) for (String u : rs.getKeys(false)) {
            List<ItemStack> l = new ArrayList<>();
            for (Object o : rs.getList(u, new ArrayList<>())) if (o instanceof ItemStack it) l.add(it);
            try {
                returns.put(UUID.fromString(u), l);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    public void startTask() {
        Bukkit.getScheduler().runTaskTimer(pl, () -> {
            long now = System.currentTimeMillis();
            Iterator<Listing> it = listings.values().iterator();
            while (it.hasNext()) {
                Listing li = it.next();
                if (li.expires > now) continue;
                it.remove();
                returns.computeIfAbsent(li.seller, k -> new ArrayList<>()).add(li.item);
                dirty = true;
                Player p = Bukkit.getPlayer(li.seller);
                if (p != null) Util.send(p, "&eEgy hirdetésed lejárt. Átvétel: &a/ah claim");
            }
        }, 20L * 60, 20L * 60);
    }

    public void flush() {
        if (!dirty) return;
        y.set("listings", null);
        for (Listing li : listings.values()) {
            String b = "listings." + li.id + ".";
            y.set(b + "seller", li.seller.toString());
            y.set(b + "name", li.sellerName);
            y.set(b + "price", li.price);
            y.set(b + "item", li.item);
            y.set(b + "expires", li.expires);
        }
        y.set("returns", null);
        for (Map.Entry<UUID, List<ItemStack>> e : returns.entrySet()) if (!e.getValue().isEmpty()) y.set("returns." + e.getKey(), e.getValue());
        y.set("next", next);
        try {
            y.save(file);
            dirty = false;
        } catch (IOException ex) {
            pl.getLogger().warning(ex.getMessage());
        }
    }

    private int limit(Player p) {
        int m = pl.getConfig().getInt("auction.max-listings", 5);
        for (int n : new int[]{10, 20, 50}) if (p.hasPermission("kc.ah.limit." + n)) m = Math.max(m, n);
        return m;
    }

    private void give(Player p, ItemStack it) {
        for (ItemStack rest : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            List<ItemStack> r = returns.get(p.getUniqueId());
            if (p.isOnline() && r != null && !r.isEmpty()) Util.send(p, "&eVan &f" + r.size() + " &eátvehető tárgyad az aukciósházban: &a/ah claim");
        }, 60L);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { Util.err(s, "Csak játékos."); return true; }
        if (a.length == 0) { openBrowse(p, 0); return true; }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "sell", "elad" -> sell(p, a);
            case "mine", "sajat" -> openMine(p);
            case "claim", "atvesz" -> {
                List<ItemStack> r = returns.get(p.getUniqueId());
                if (r == null || r.isEmpty()) { Util.err(p, "Nincs átvehető tárgyad."); break; }
                int n = r.size();
                for (ItemStack it : r) give(p, it);
                r.clear();
                dirty = true;
                Util.send(p, "&aÁtvettél &f" + n + " &atárgyat.");
            }
            default -> Util.send(p, "&e/ah &7– böngészés | &e/ah sell <ár> &7| &e/ah mine &7| &e/ah claim");
        }
        return true;
    }

    private void sell(Player p, String[] a) {
        Double price = a.length > 1 ? Util.num(a[1]) : null;
        if (price == null) { Util.err(p, "Használat: /ah sell <ár>"); return; }
        double min = pl.getConfig().getDouble("auction.min-price", 1), max = pl.getConfig().getDouble("auction.max-price", 100000000);
        if (price < min || price > max) { Util.err(p, "Az ár " + Util.money(min) + " és " + Util.money(max) + " között lehet."); return; }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR) { Util.err(p, "Tarts a kezedben egy tárgyat."); return; }
        long mine = listings.values().stream().filter(x -> x.seller.equals(p.getUniqueId())).count();
        if (mine >= limit(p)) { Util.err(p, "Elérted a hirdetési limitet (" + limit(p) + ")."); return; }
        Listing li = new Listing();
        li.id = "L" + (next++);
        li.seller = p.getUniqueId();
        li.sellerName = p.getName();
        li.price = Math.round(price * 100) / 100.0;
        li.item = hand.clone();
        li.expires = System.currentTimeMillis() + pl.getConfig().getLong("auction.duration-hours", 48) * 3600_000L;
        p.getInventory().setItemInMainHand(null);
        listings.put(li.id, li);
        dirty = true;
        String desc = li.item.getAmount() + "x " + Util.nice(li.item.getType());
        Util.send(p, "&aMeghirdetted: &f" + desc + " &7– &6" + Util.money(li.price));
        if (pl.getConfig().getBoolean("auction.broadcast", true))
            Bukkit.broadcast(Util.comp("&6[Aukció] &e" + p.getName() + " &7árul: &f" + desc + " &7– &6" + Util.money(li.price) + " &8(/ah)"));
    }

    private ItemStack display(Listing li, boolean mine) {
        ItemStack d = li.item.clone();
        ItemMeta m = d.getItemMeta();
        List<String> lore = m.hasLore() && m.getLore() != null ? new ArrayList<>(m.getLore()) : new ArrayList<>();
        lore.add(Util.c("&8-------------"));
        lore.add(Util.c("&7Eladó: &f" + li.sellerName));
        lore.add(Util.c("&7Ár: &6" + Util.money(li.price)));
        lore.add(Util.c("&7Lejár: &f" + Util.time(li.expires - System.currentTimeMillis())));
        lore.add(Util.c(mine ? "&cKattints a visszavonáshoz" : "&aKattints a vásárláshoz"));
        m.setLore(lore);
        d.setItemMeta(m);
        return d;
    }

    private void openBrowse(Player p, int page) {
        List<Listing> all = new ArrayList<>(listings.values());
        Collections.reverse(all);
        int pages = Math.max(1, (all.size() + 44) / 45);
        page = Math.max(0, Math.min(page, pages - 1));
        Gui g = new Gui("ah-browse");
        g.page = page;
        g.inv = Bukkit.createInventory(g, 54, Util.comp("&6&lAukciósház &8(" + (page + 1) + "/" + pages + ")"));
        for (int i = 0; i < 45; i++) {
            int idx = page * 45 + i;
            if (idx >= all.size()) break;
            g.inv.setItem(i, display(all.get(idx), false));
            g.slots.put(i, "L:" + all.get(idx).id);
        }
        for (int i = 45; i < 54; i++) g.inv.setItem(i, Util.item(Material.GRAY_STAINED_GLASS_PANE, " "));
        if (page > 0) { g.inv.setItem(45, Util.item(Material.ARROW, "&e◀ Előző")); g.slots.put(45, "nav:prev"); }
        int ret = returns.getOrDefault(p.getUniqueId(), List.of()).size();
        g.inv.setItem(48, Util.item(Material.CHEST, "&eÁtvehető tárgyak: &f" + ret, "&7Kattints az átvételhez")); g.slots.put(48, "nav:claim");
        g.inv.setItem(50, Util.item(Material.WRITABLE_BOOK, "&aSaját hirdetéseid", "&7Visszavonáshoz kattints")); g.slots.put(50, "nav:mine");
        if (page < pages - 1) { g.inv.setItem(53, Util.item(Material.ARROW, "&eKövetkező ▶")); g.slots.put(53, "nav:next"); }
        p.openInventory(g.inv);
    }

    private void openMine(Player p) {
        Gui g = new Gui("ah-mine");
        g.inv = Bukkit.createInventory(g, 54, Util.comp("&6Saját hirdetéseid"));
        int i = 0;
        for (Listing li : listings.values()) {
            if (!li.seller.equals(p.getUniqueId()) || i >= 45) continue;
            g.inv.setItem(i, display(li, true));
            g.slots.put(i++, "L:" + li.id);
        }
        g.inv.setItem(49, Util.item(Material.BARRIER, "&cVissza")); g.slots.put(49, "nav:back");
        p.openInventory(g.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Gui g) || !g.type.startsWith("ah-")) return;
        e.setCancelled(true);
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getInventory()) return;
        Player p = (Player) e.getWhoClicked();
        String v = g.slots.get(e.getSlot());
        if (v == null) return;
        switch (v) {
            case "nav:prev" -> openBrowse(p, g.page - 1);
            case "nav:next" -> openBrowse(p, g.page + 1);
            case "nav:mine" -> openMine(p);
            case "nav:back" -> openBrowse(p, 0);
            case "nav:claim" -> { p.closeInventory(); p.performCommand("ah claim"); }
            default -> {
                if (!v.startsWith("L:")) return;
                Listing li = listings.get(v.substring(2));
                if (li == null) { Util.err(p, "Ez a hirdetés már nem elérhető."); refresh(p, g); return; }
                if (g.type.equals("ah-mine")) {
                    listings.remove(li.id);
                    dirty = true;
                    give(p, li.item);
                    Util.send(p, "&aHirdetés visszavonva.");
                    openMine(p);
                } else buy(p, li, g);
            }
        }
    }

    private void refresh(Player p, Gui g) {
        if (g.type.equals("ah-mine")) openMine(p); else openBrowse(p, g.page);
    }

    private void buy(Player p, Listing li, Gui g) {
        if (li.seller.equals(p.getUniqueId())) { Util.err(p, "A saját tárgyadat nem veheted meg (/ah mine)."); return; }
        if (!pl.eco.take(p.getUniqueId(), li.price)) { Util.err(p, "Nincs elég pénzed: " + Util.money(li.price)); return; }
        listings.remove(li.id);
        dirty = true;
        double gain = li.price * (1 - pl.getConfig().getDouble("auction.tax-percent", 5) / 100.0);
        pl.eco.add(li.seller, gain);
        give(p, li.item);
        String desc = li.item.getAmount() + "x " + Util.nice(li.item.getType());
        Util.send(p, "&aMegvetted: &f" + desc + " &7(&c-" + Util.money(li.price) + "&7)");
        Player sp = Bukkit.getPlayer(li.seller);
        if (sp != null) Util.send(sp, "&e" + p.getName() + " &7megvette: &f" + desc + " &7(&a+" + Util.money(gain) + "&7)");
        openBrowse(p, g.page);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Gui g && g.type.startsWith("ah-")) e.setCancelled(true);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 ? List.of("sell", "mine", "claim") : List.of();
    }
}
