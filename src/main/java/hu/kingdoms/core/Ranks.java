package hu.kingdoms.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class Ranks {
    private final KC pl;
    private final File file;
    private final YamlConfiguration y;
    private final Map<UUID, PermissionAttachment> att = new HashMap<>();
    private boolean dirty;

    public Ranks(KC pl) {
        this.pl = pl;
        file = new File(pl.getDataFolder(), "ranks.yml");
        y = YamlConfiguration.loadConfiguration(file);
        if (!y.isConfigurationSection("ranks")) {
            def("default", "&7", 0, null);
            def("vip", "&a[VIP] ", 10, "default", "kc.homes.5", "kc.ah.limit.10", "kc.chatcolor");
            def("mvp", "&b[MVP] ", 20, "vip", "kc.homes.10", "kc.ah.limit.20");
            def("helper", "&9[Helper] ", 50, "default", "kc.vanish", "kc.invsee", "minecraft.command.kick");
            def("mod", "&2[Mod] ", 60, "mvp", "kc.mod", "kc.broadcast", "minecraft.command.kick", "minecraft.command.ban",
                    "minecraft.command.pardon", "minecraft.command.teleport", "minecraft.command.tp");
            def("admin", "&c[Admin] ", 90, "mod", "kc.admin", "minecraft.command.gamemode", "minecraft.command.give",
                    "minecraft.command.time", "minecraft.command.weather", "minecraft.command.clear");
            def("owner", "&4[Owner] ", 100, "admin", "kc.homes.50", "kc.ah.limit.50");
            dirty = true;
            flush();
        }
    }

    private void def(String n, String prefix, int w, String inh, String... perms) {
        y.set("ranks." + n + ".prefix", prefix);
        y.set("ranks." + n + ".weight", w);
        if (inh != null) y.set("ranks." + n + ".inherits", inh);
        y.set("ranks." + n + ".permissions", new ArrayList<>(Arrays.asList(perms)));
    }

    public boolean exists(String n) { return n != null && y.isConfigurationSection("ranks." + n.toLowerCase(Locale.ROOT)); }

    public List<String> names() {
        ConfigurationSection s = y.getConfigurationSection("ranks");
        List<String> l = new ArrayList<>();
        if (s != null) l.addAll(s.getKeys(false));
        l.sort(Comparator.comparingInt(n -> y.getInt("ranks." + n + ".weight")));
        return l;
    }

    public String rankOf(UUID u) {
        String r = y.getString("players." + u, "default");
        return exists(r) ? r : "default";
    }

    public String prefixOf(UUID u) { return y.getString("ranks." + rankOf(u) + ".prefix", ""); }

    public String prefixOfRank(String r) { return y.getString("ranks." + r + ".prefix", ""); }

    public int weightOf(UUID u) { return y.getInt("ranks." + rankOf(u) + ".weight", 0); }

    public void setRank(UUID u, String rank) {
        y.set("players." + u, rank.toLowerCase(Locale.ROOT));
        dirty = true;
        Player p = pl.getServer().getPlayer(u);
        if (p != null) apply(p);
    }

    public String create(String name, String prefix) {
        name = name.toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9_]{2,16}")) return "Érvénytelen név.";
        if (exists(name)) return "Már létezik.";
        def(name, prefix, 1, "default");
        dirty = true;
        return null;
    }

    public boolean delete(String name) {
        name = name.toLowerCase(Locale.ROOT);
        if (name.equals("default") || !exists(name)) return false;
        y.set("ranks." + name, null);
        dirty = true;
        for (Player p : pl.getServer().getOnlinePlayers()) apply(p);
        return true;
    }

    public void setPrefix(String rank, String prefix) {
        y.set("ranks." + rank.toLowerCase(Locale.ROOT) + ".prefix", prefix);
        dirty = true;
        for (Player p : pl.getServer().getOnlinePlayers()) apply(p);
    }

    public void setInherits(String rank, String parent) {
        y.set("ranks." + rank.toLowerCase(Locale.ROOT) + ".inherits", parent == null ? null : parent.toLowerCase(Locale.ROOT));
        dirty = true;
        for (Player p : pl.getServer().getOnlinePlayers()) apply(p);
    }

    public List<String> perms(String rank) { return y.getStringList("ranks." + rank.toLowerCase(Locale.ROOT) + ".permissions"); }

    public void editPerm(String rank, String perm, boolean add) {
        String path = "ranks." + rank.toLowerCase(Locale.ROOT) + ".permissions";
        List<String> l = new ArrayList<>(y.getStringList(path));
        if (add) { if (!l.contains(perm)) l.add(perm); } else l.remove(perm);
        y.set(path, l);
        dirty = true;
        for (Player p : pl.getServer().getOnlinePlayers()) apply(p);
    }

    private void collect(String r, Map<String, Boolean> out, Set<String> seen) {
        if (r == null || !seen.add(r) || !exists(r)) return;
        collect(y.getString("ranks." + r + ".inherits"), out, seen);
        for (String p : y.getStringList("ranks." + r + ".permissions")) {
            boolean v = !p.startsWith("-");
            out.put(v ? p : p.substring(1), v);
        }
    }

    public void apply(Player p) {
        remove(p);
        PermissionAttachment a = p.addAttachment(pl);
        Map<String, Boolean> m = new LinkedHashMap<>();
        collect(rankOf(p.getUniqueId()), m, new HashSet<>());
        for (Map.Entry<String, Boolean> e : m.entrySet()) a.setPermission(e.getKey(), e.getValue());
        att.put(p.getUniqueId(), a);
        p.recalculatePermissions();
        p.playerListName(Util.comp(prefixOf(p.getUniqueId()) + p.getName()));
    }

    public void remove(Player p) {
        PermissionAttachment old = att.remove(p.getUniqueId());
        if (old != null) {
            try {
                p.removeAttachment(old);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    public void flush() {
        if (!dirty) return;
        try {
            y.save(file);
            dirty = false;
        } catch (IOException e) {
            pl.getLogger().warning(e.getMessage());
        }
    }
}
