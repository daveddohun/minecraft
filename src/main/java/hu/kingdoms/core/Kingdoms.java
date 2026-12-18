package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class Kingdoms {
    public enum Role {
        MEMBER("Polgár"), OFFICER("Tiszt"), LEADER("Uralkodó");
        public final String hu;
        Role(String h) { hu = h; }
    }

    public static class Kingdom {
        public String name, tag;
        public UUID leader;
        public double bank;
        public Location home;
        public long created = System.currentTimeMillis();
        public final Map<UUID, Role> members = new LinkedHashMap<>();
        public final Set<String> claims = new HashSet<>(), allies = new HashSet<>(), enemies = new HashSet<>();

        public String key() { return name.toLowerCase(Locale.ROOT); }

        public int online() {
            int n = 0;
            for (UUID u : members.keySet()) if (Bukkit.getPlayer(u) != null) n++;
            return n;
        }

        public void broadcast(String msg) {
            for (UUID u : members.keySet()) {
                Player p = Bukkit.getPlayer(u);
                if (p != null) Util.send(p, msg);
            }
        }
    }

    public record Invite(String kingdom, long expires) {}

    private final KC pl;
    private final File file;
    private final YamlConfiguration y;
    private final Map<String, Kingdom> kingdoms = new LinkedHashMap<>();
    private final Map<UUID, Kingdom> byPlayer = new HashMap<>();
    private final Map<String, Kingdom> owners = new HashMap<>();
    public final Map<UUID, Invite> invites = new HashMap<>();
    public final Map<String, Set<String>> allyReq = new HashMap<>();
    public boolean dirty;

    public Kingdoms(KC pl) {
        this.pl = pl;
        file = new File(pl.getDataFolder(), "kingdoms.yml");
        y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("k");
        if (s == null) return;
        for (String key : s.getKeys(false)) {
            try {
                ConfigurationSection c = s.getConfigurationSection(key);
                Kingdom k = new Kingdom();
                k.name = c.getString("name", key);
                k.tag = c.getString("tag", "KNG");
                k.leader = UUID.fromString(c.getString("leader"));
                k.bank = c.getDouble("bank");
                k.home = c.getLocation("home");
                k.created = c.getLong("created");
                for (String m : c.getStringList("members")) {
                    String[] p = m.split(":");
                    k.members.put(UUID.fromString(p[0]), Role.valueOf(p[1]));
                }
                k.claims.addAll(c.getStringList("claims"));
                k.allies.addAll(c.getStringList("allies"));
                k.enemies.addAll(c.getStringList("enemies"));
                register(k);
            } catch (Exception e) {
                pl.getLogger().warning("Hibás királyság bejegyzés: " + key + " - " + e.getMessage());
            }
        }
    }

    private void register(Kingdom k) {
        kingdoms.put(k.key(), k);
        for (UUID u : k.members.keySet()) byPlayer.put(u, k);
        for (String c : k.claims) owners.put(c, k);
    }

    public static String key(String world, int cx, int cz) { return world + ";" + cx + ";" + cz; }

    public Kingdom of(UUID u) { return byPlayer.get(u); }

    public Kingdom byName(String n) { return n == null ? null : kingdoms.get(n.toLowerCase(Locale.ROOT)); }

    public Collection<Kingdom> all() { return kingdoms.values(); }

    public Kingdom ownerOf(String world, int cx, int cz) { return owners.get(key(world, cx, cz)); }

    public Kingdom at(Location l) {
        if (l == null || l.getWorld() == null) return null;
        return ownerOf(l.getWorld().getName(), l.getBlockX() >> 4, l.getBlockZ() >> 4);
    }

    public int maxClaims(Kingdom k) {
        return pl.getConfig().getInt("kingdoms.base-claims", 5)
                + pl.getConfig().getInt("kingdoms.claims-per-member", 3) * k.members.size();
    }

    public Kingdom create(Player p, String name, String tag) {
        Kingdom k = new Kingdom();
        k.name = name;
        k.tag = tag;
        k.leader = p.getUniqueId();
        k.home = p.getLocation();
        k.members.put(p.getUniqueId(), Role.LEADER);
        Location l = p.getLocation();
        k.claims.add(key(l.getWorld().getName(), l.getBlockX() >> 4, l.getBlockZ() >> 4));
        register(k);
        dirty = true;
        return k;
    }

    public void disband(Kingdom k) {
        kingdoms.remove(k.key());
        for (UUID u : k.members.keySet()) byPlayer.remove(u);
        for (String c : k.claims) owners.remove(c);
        for (Kingdom o : kingdoms.values()) {
            o.allies.remove(k.key());
            o.enemies.remove(k.key());
        }
        dirty = true;
    }

    public void join(Kingdom k, UUID u) {
        k.members.put(u, Role.MEMBER);
        byPlayer.put(u, k);
        dirty = true;
    }

    public void leave(Kingdom k, UUID u) {
        k.members.remove(u);
        byPlayer.remove(u);
        dirty = true;
    }

    public void claim(Kingdom k, String world, int cx, int cz) {
        String key = key(world, cx, cz);
        k.claims.add(key);
        owners.put(key, k);
        dirty = true;
    }

    public void unclaim(Kingdom k, String world, int cx, int cz) {
        String key = key(world, cx, cz);
        k.claims.remove(key);
        owners.remove(key);
        dirty = true;
    }

    public void flush() {
        if (!dirty) return;
        y.set("k", null);
        for (Kingdom k : kingdoms.values()) {
            String b = "k." + k.key() + ".";
            y.set(b + "name", k.name);
            y.set(b + "tag", k.tag);
            y.set(b + "leader", k.leader.toString());
            y.set(b + "bank", k.bank);
            y.set(b + "home", k.home);
            y.set(b + "created", k.created);
            List<String> m = new ArrayList<>();
            for (Map.Entry<UUID, Role> e : k.members.entrySet()) m.add(e.getKey() + ":" + e.getValue().name());
            y.set(b + "members", m);
            y.set(b + "claims", new ArrayList<>(k.claims));
            y.set(b + "allies", new ArrayList<>(k.allies));
            y.set(b + "enemies", new ArrayList<>(k.enemies));
        }
        try {
            y.save(file);
            dirty = false;
        } catch (IOException e) {
            pl.getLogger().warning(e.getMessage());
        }
    }
}
