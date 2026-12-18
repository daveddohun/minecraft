package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@SuppressWarnings("deprecation")
public class Cmds implements CommandExecutor, TabCompleter {
    private final KC pl;
    private final File homesFile;
    private final YamlConfiguration homes;
    private boolean homesDirty;
    private record Req(UUID from, long exp) {}
    private final Map<UUID, Req> tpa = new HashMap<>();
    private final Map<UUID, Long> rtpCd = new HashMap<>();

    public Cmds(KC pl) {
        this.pl = pl;
        homesFile = new File(pl.getDataFolder(), "homes.yml");
        homes = YamlConfiguration.loadConfiguration(homesFile);
    }

    public void flush() {
        if (!homesDirty) return;
        try {
            homes.save(homesFile);
            homesDirty = false;
        } catch (IOException e) {
            pl.getLogger().warning(e.getMessage());
        }
    }

    private OfflinePlayer off(String n) {
        Player on = Bukkit.getPlayerExact(n);
        if (on != null) return on;
        OfflinePlayer op = Bukkit.getOfflinePlayer(n);
        return op.hasPlayedBefore() ? op : null;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        String n = c.getName().toLowerCase(Locale.ROOT);
        switch (n) {
            case "eco": eco(s, a); return true;
            case "baltop": baltop(s); return true;
            case "balance": balance(s, a); return true;
            case "kadmin": kadmin(s, a); return true;
            case "broadcast":
                if (a.length == 0) Util.err(s, "Használat: /broadcast <üzenet>");
                else Bukkit.broadcast(Util.comp("&6&l[Közlemény] &f" + Util.join(a, 0)));
                return true;
            default: break;
        }
        if (!(s instanceof Player p)) { Util.err(s, "Ezt csak játékos használhatja."); return true; }
        UUID id = p.getUniqueId();
        switch (n) {
            case "spawn" -> pl.tele.teleport(p, pl.spawn(), "spawn");
            case "setspawn" -> { pl.setSpawn(p.getLocation()); p.getWorld().setSpawnLocation(p.getLocation()); Util.send(p, "&aSpawn beállítva."); }
            case "buildspawn" -> buildSpawn(p);
            case "sethome" -> setHome(p, a.length > 0 ? a[0] : "home");
            case "home" -> home(p, a.length > 0 ? a[0] : "home");
            case "delhome" -> delHome(p, a);
            case "homes" -> listHomes(p);
            case "tpa" -> tpa(p, a);
            case "tpaccept" -> tpaccept(p, true);
            case "tpdeny" -> tpaccept(p, false);
            case "back" -> {
                Location b = pl.tele.back(id);
                if (b == null) Util.err(p, "Nincs hova visszamenni."); else pl.tele.teleport(p, b, "előző hely");
            }
            case "rtp" -> rtp(p);
            case "pay" -> pay(p, a);
            case "fly" -> {
                boolean on = !p.getAllowFlight();
                p.setAllowFlight(on);
                if (!on) p.setFlying(false);
                Util.send(p, "Repülés: " + (on ? "&aBE" : "&cKI"));
            }
            case "heal" -> {
                Player t = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : p;
                if (t == null) { Util.err(p, "Játékos nem található."); break; }
                t.setHealth(t.getMaxHealth());
                t.setFoodLevel(20);
                t.setSaturation(20f);
                t.setFireTicks(0);
                Util.send(t, "&aMeggyógyultál.");
            }
            case "god" -> {
                boolean on = pl.god.add(id);
                if (!on) pl.god.remove(id);
                Util.send(p, "God mód: " + (on ? "&aBE" : "&cKI"));
            }
            case "vanish" -> {
                if (pl.vanished.remove(id)) {
                    for (Player o : Bukkit.getOnlinePlayers()) o.showPlayer(pl, p);
                    Util.send(p, "Vanish: &cKI");
                } else {
                    pl.vanished.add(id);
                    for (Player o : Bukkit.getOnlinePlayers()) if (!o.hasPermission("kc.mod")) o.hidePlayer(pl, p);
                    Util.send(p, "Vanish: &aBE");
                }
            }
            case "invsee" -> {
                Player t = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : null;
                if (t == null) Util.err(p, "Használat: /invsee <játékos> (online)"); else p.openInventory(t.getInventory());
            }
            case "bypass" -> {
                boolean on = pl.bypass.add(id);
                if (!on) pl.bypass.remove(id);
                Util.send(p, "Védelem megkerülése: " + (on ? "&aBE" : "&cKI"));
            }
            default -> { }
        }
        return true;
    }

    // ---------- gazdaság ----------
    private void balance(CommandSender s, String[] a) {
        if (a.length > 0) {
            OfflinePlayer t = off(a[0]);
            if (t == null) { Util.err(s, "Ismeretlen játékos."); return; }
            Util.send(s, "&e" + a[0] + " &7egyenlege: &a" + Util.money(pl.eco.get(t.getUniqueId())));
        } else if (s instanceof Player p) {
            Util.send(p, "Egyenleged: &a" + Util.money(pl.eco.get(p.getUniqueId())));
        }
    }

    private void pay(Player p, String[] a) {
        if (a.length < 2) { Util.err(p, "Használat: /pay <játékos> <összeg>"); return; }
        Player t = Bukkit.getPlayerExact(a[0]);
        Double amt = Util.num(a[1]);
        if (t == null || t.equals(p)) { Util.err(p, "Érvénytelen játékos."); return; }
        if (amt == null || amt <= 0) { Util.err(p, "Érvénytelen összeg."); return; }
        if (!pl.eco.take(p.getUniqueId(), amt)) { Util.err(p, "Nincs elég pénzed."); return; }
        pl.eco.add(t.getUniqueId(), amt);
        Util.send(p, "Küldtél &a" + Util.money(amt) + " &7részére: &e" + t.getName());
        Util.send(t, "&e" + p.getName() + " &7küldött neked &a" + Util.money(amt) + "&7-t.");
    }

    private void baltop(CommandSender s) {
        Util.send(s, "&6Leggazdagabb játékosok:");
        int i = 1;
        for (Map.Entry<UUID, Double> e : pl.eco.top(10)) {
            String name = Bukkit.getOfflinePlayer(e.getKey()).getName();
            Util.raw(s, "&e" + (i++) + ". &f" + (name == null ? "?" : name) + " &8- &a" + Util.money(e.getValue()));
        }
    }

    private void eco(CommandSender s, String[] a) {
        if (a.length < 2) { Util.err(s, "Használat: /eco <give|take|set|reset> <játékos> [összeg]"); return; }
        OfflinePlayer t = off(a[1]);
        if (t == null) { Util.err(s, "Ismeretlen játékos."); return; }
        String op = a[0].toLowerCase(Locale.ROOT);
        if (op.equals("reset")) {
            pl.eco.set(t.getUniqueId(), pl.getConfig().getDouble("economy.start-balance", 1000));
            Util.send(s, "&aVisszaállítva.");
            return;
        }
        Double amt = a.length > 2 ? Util.num(a[2]) : null;
        if (amt == null || amt < 0) { Util.err(s, "Érvénytelen összeg."); return; }
        switch (op) {
            case "give" -> pl.eco.add(t.getUniqueId(), amt);
            case "take" -> pl.eco.set(t.getUniqueId(), pl.eco.get(t.getUniqueId()) - amt);
            case "set" -> pl.eco.set(t.getUniqueId(), amt);
            default -> { Util.err(s, "Ismeretlen művelet."); return; }
        }
        Util.send(s, "&e" + a[1] + " &7új egyenlege: &a" + Util.money(pl.eco.get(t.getUniqueId())));
    }

    // ---------- otthonok / tpa / rtp ----------
    private int maxHomes(Player p) {
        int m = pl.getConfig().getInt("homes.default", 2);
        for (int n : new int[]{3, 5, 10, 20, 50}) if (p.hasPermission("kc.homes." + n)) m = Math.max(m, n);
        return m;
    }

    private void setHome(Player p, String name) {
        name = name.toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9_]{1,16}")) { Util.err(p, "Érvénytelen név."); return; }
        Kingdoms.Kingdom at = pl.kingdoms.at(p.getLocation());
        if (at != null && at != pl.kingdoms.of(p.getUniqueId()) && !pl.bypass.contains(p.getUniqueId())) {
            Util.err(p, "Idegen királyság területén nem állíthatsz otthont."); return;
        }
        String base = "h." + p.getUniqueId();
        ConfigurationSection s = homes.getConfigurationSection(base);
        int count = s == null ? 0 : s.getKeys(false).size();
        if (!homes.contains(base + "." + name) && count >= maxHomes(p)) { Util.err(p, "Elérted a maximum otthonok számát (" + maxHomes(p) + ")."); return; }
        homes.set(base + "." + name, p.getLocation());
        homesDirty = true;
        Util.send(p, "&aOtthon &e" + name + " &abeállítva.");
    }

    private void home(Player p, String name) {
        Location l = homes.getLocation("h." + p.getUniqueId() + "." + name.toLowerCase(Locale.ROOT));
        if (l == null) { Util.err(p, "Nincs ilyen otthonod. Lista: /homes"); return; }
        pl.tele.teleport(p, l, name);
    }

    private void delHome(Player p, String[] a) {
        if (a.length < 1) { Util.err(p, "Használat: /delhome <név>"); return; }
        String path = "h." + p.getUniqueId() + "." + a[0].toLowerCase(Locale.ROOT);
        if (!homes.contains(path)) { Util.err(p, "Nincs ilyen otthon."); return; }
        homes.set(path, null);
        homesDirty = true;
        Util.send(p, "&aTörölve.");
    }

    private void listHomes(Player p) {
        ConfigurationSection s = homes.getConfigurationSection("h." + p.getUniqueId());
        Util.send(p, "Otthonaid (" + (s == null ? 0 : s.getKeys(false).size()) + "/" + maxHomes(p) + "): &e"
                + (s == null || s.getKeys(false).isEmpty() ? "-" : String.join("&7, &e", s.getKeys(false))));
    }

    private void tpa(Player p, String[] a) {
        if (a.length < 1) { Util.err(p, "Használat: /tpa <játékos>"); return; }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null || t.equals(p)) { Util.err(p, "Érvénytelen játékos."); return; }
        tpa.put(t.getUniqueId(), new Req(p.getUniqueId(), System.currentTimeMillis() + 60000));
        Util.send(p, "&aKérés elküldve: &e" + t.getName());
        Util.send(t, "&e" + p.getName() + " &7hozzád szeretne teleportálni. &a/tpaccept &7vagy &c/tpdeny &7(60 mp)");
    }

    private void tpaccept(Player p, boolean yes) {
        Req r = tpa.remove(p.getUniqueId());
        if (r == null || r.exp() < System.currentTimeMillis()) { Util.err(p, "Nincs függő kérésed."); return; }
        Player from = Bukkit.getPlayer(r.from());
        if (from == null) { Util.err(p, "A kérő már nem online."); return; }
        if (!yes) { Util.send(p, "&cElutasítva."); Util.send(from, "&c" + p.getName() + " elutasította a kérésed."); return; }
        Util.send(p, "&aElfogadva.");
        pl.tele.teleport(from, p.getLocation(), p.getName());
    }

    private void rtp(Player p) {
        long now = System.currentTimeMillis();
        Long cd = rtpCd.get(p.getUniqueId());
        if (!p.hasPermission("kc.admin") && cd != null && now < cd) {
            Util.err(p, "Várj még " + ((cd - now) / 1000) + " mp-et."); return;
        }
        World w = p.getWorld().getEnvironment() == World.Environment.NORMAL ? p.getWorld() : Bukkit.getWorlds().get(0);
        Util.send(p, "&7Biztonságos hely keresése...");
        rtpTry(p, w, 12);
    }

    private void rtpTry(Player p, World w, int tries) {
        if (tries <= 0) { Util.err(p, "Nem találtam biztonságos helyet, próbáld újra."); return; }
        int radius = pl.getConfig().getInt("rtp.radius", 3000), min = pl.getConfig().getInt("rtp.min", 300);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Location c = pl.spawn().getWorld().equals(w) ? pl.spawn() : w.getSpawnLocation();
        int dx = r.nextInt(-radius, radius + 1), dz = r.nextInt(-radius, radius + 1);
        if (Math.abs(dx) < min && Math.abs(dz) < min) { rtpTry(p, w, tries); return; }
        int x = c.getBlockX() + dx, z = c.getBlockZ() + dz;
        w.getChunkAtAsync(x >> 4, z >> 4).thenAccept(ch -> {
            if (!p.isOnline()) return;
            int y = w.getHighestBlockYAt(x, z);
            Location dest = new Location(w, x + 0.5, y + 1, z + 0.5);
            if (!w.getWorldBorder().isInside(dest) || w.getBlockAt(x, y, z).isLiquid()
                    || pl.kingdoms.at(dest) != null || pl.inSpawn(dest)) {
                rtpTry(p, w, tries - 1);
                return;
            }
            rtpCd.put(p.getUniqueId(), System.currentTimeMillis() + pl.getConfig().getInt("rtp.cooldown", 300) * 1000L);
            pl.tele.teleport(p, dest, "a vadon");
        });
    }

    // ---------- kingdom admin ----------
    private void kadmin(CommandSender s, String[] a) {
        if (a.length == 0) { Util.send(s, "/kadmin disband <név> | unclaim | claim <név> | tp <név> | setbank <név> <összeg>"); return; }
        String sub = a[0].toLowerCase(Locale.ROOT);
        Kingdoms.Kingdom k = a.length > 1 ? pl.kingdoms.byName(a[1]) : null;
        switch (sub) {
            case "disband" -> {
                if (k == null) { Util.err(s, "Nincs ilyen királyság."); return; }
                pl.kingdoms.disband(k);
                Util.send(s, "&aFeloszlatva: " + k.name);
            }
            case "setbank" -> {
                Double amt = a.length > 2 ? Util.num(a[2]) : null;
                if (k == null || amt == null) { Util.err(s, "Használat: /kadmin setbank <név> <összeg>"); return; }
                k.bank = amt;
                pl.kingdoms.dirty = true;
                Util.send(s, "&aBank beállítva.");
            }
            case "unclaim", "claim", "tp" -> {
                if (!(s instanceof Player p)) { Util.err(s, "Csak játékos."); return; }
                Location l = p.getLocation();
                int cx = l.getBlockX() >> 4, cz = l.getBlockZ() >> 4;
                String wn = l.getWorld().getName();
                if (sub.equals("tp")) {
                    if (k == null || k.home == null) { Util.err(s, "Nincs ilyen királyság."); return; }
                    p.teleport(k.home);
                } else if (sub.equals("unclaim")) {
                    Kingdoms.Kingdom o = pl.kingdoms.ownerOf(wn, cx, cz);
                    if (o == null) { Util.err(s, "Ez a chunk nem claimelt."); return; }
                    pl.kingdoms.unclaim(o, wn, cx, cz);
                    Util.send(s, "&aChunk felszabadítva (" + o.name + ").");
                } else {
                    if (k == null) { Util.err(s, "Használat: /kadmin claim <név>"); return; }
                    if (pl.kingdoms.ownerOf(wn, cx, cz) != null) { Util.err(s, "Már claimelt."); return; }
                    pl.kingdoms.claim(k, wn, cx, cz);
                    Util.send(s, "&aChunk hozzáadva: " + k.name);
                }
            }
            default -> Util.err(s, "Ismeretlen alparancs.");
        }
    }

    // ---------- spawn építő ----------
    private void buildSpawn(Player p) {
        Location c = p.getLocation().getBlock().getLocation();
        World w = c.getWorld();
        int cx = c.getBlockX(), cy = c.getBlockY() - 1, cz = c.getBlockZ(), R = 18;
        for (int dx = -R - 1; dx <= R + 1; dx++) {
            for (int dz = -R - 1; dz <= R + 1; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > R) continue;
                Material m;
                if (d >= R - 1) m = Material.POLISHED_BLACKSTONE_BRICKS;
                else if (Math.abs(dx) <= 1 || Math.abs(dz) <= 1) m = Material.STONE_BRICKS;
                else m = ((dx + dz) & 1) == 0 ? Material.POLISHED_ANDESITE : Material.SMOOTH_STONE;
                int x = cx + dx, z = cz + dz;
                w.getBlockAt(x, cy - 1, z).setType(Material.STONE_BRICKS, false);
                w.getBlockAt(x, cy, z).setType(m, false);
                for (int y = 1; y <= 9; y++) w.getBlockAt(x, cy + y, z).setType(Material.AIR, false);
            }
        }
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                int x = cx + dx, z = cz + dz;
                if (d <= 3.5) w.getBlockAt(x, cy, z).setType(Material.QUARTZ_BLOCK, false);
                if (d > 2.5 && d <= 3.5) w.getBlockAt(x, cy + 1, z).setType(Material.QUARTZ_BLOCK, false);
                else if (d <= 2.5) w.getBlockAt(x, cy + 1, z).setType(Material.WATER, false);
            }
        }
        for (int y = 1; y <= 4; y++) w.getBlockAt(cx, cy + y, cz).setType(Material.QUARTZ_PILLAR, false);
        w.getBlockAt(cx, cy + 5, cz).setType(Material.SEA_LANTERN, false);
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4 + Math.PI / 8;
            int x = cx + (int) Math.round(Math.cos(ang) * (R - 3)), z = cz + (int) Math.round(Math.sin(ang) * (R - 3));
            for (int y = 1; y <= 5; y++) w.getBlockAt(x, cy + y, z).setType(Material.QUARTZ_PILLAR, false);
            w.getBlockAt(x, cy + 6, z).setType(Material.LANTERN, false);
        }
        Location sp = new Location(w, cx + 0.5, cy + 1, cz + 6.5, 180f, 0f);
        pl.setSpawn(sp);
        w.setSpawnLocation(sp);
        Util.send(p, "&aSpawn felépítve és beállítva! &7(védett sugár: &f" + pl.getConfig().getInt("spawn.protection-radius", 64) + " &7blokk)");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (c.getName().equalsIgnoreCase("eco") && a.length == 1) return List.of("give", "take", "set", "reset");
        if (c.getName().equalsIgnoreCase("kadmin") && a.length == 1) return List.of("disband", "unclaim", "claim", "tp", "setbank");
        return null;
    }
}
