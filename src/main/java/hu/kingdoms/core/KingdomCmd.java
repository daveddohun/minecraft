package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Collectors;

@SuppressWarnings("deprecation")
public class KingdomCmd implements CommandExecutor, TabCompleter {
    private final KC pl;
    private final Kingdoms km;
    private static final List<String> SUBS = List.of("create", "invite", "accept", "leave", "kick", "promote", "demote",
            "transfer", "disband", "info", "list", "sethome", "spawn", "claim", "unclaim", "map", "deposit", "withdraw",
            "ally", "unally", "war", "peace", "help");

    public KingdomCmd(KC pl) { this.pl = pl; this.km = pl.kingdoms; }

    private boolean officer(Player p, Kingdoms.Kingdom k) {
        Kingdoms.Role r = k.members.get(p.getUniqueId());
        return r != null && r.ordinal() >= Kingdoms.Role.OFFICER.ordinal();
    }

    private boolean leader(Player p, Kingdoms.Kingdom k) { return p.getUniqueId().equals(k.leader); }

    private boolean in(Player p, Kingdoms.Kingdom k) {
        if (k == null) { Util.err(p, "Nem vagy királyságban."); return false; }
        return true;
    }

    private UUID member(Kingdoms.Kingdom k, String name) {
        for (UUID u : k.members.keySet()) {
            String n = Bukkit.getOfflinePlayer(u).getName();
            if (n != null && n.equalsIgnoreCase(name)) return u;
        }
        return null;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { Util.err(s, "Csak játékos."); return true; }
        Kingdoms.Kingdom k = km.of(p.getUniqueId());
        if (c.getName().equalsIgnoreCase("kchat")) { chat(p, k, a); return true; }
        if (a.length == 0) { help(p); return true; }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "create", "alapit" -> create(p, k, a);
            case "invite", "meghiv" -> invite(p, k, a);
            case "accept", "join" -> accept(p, k, a);
            case "leave", "kilep" -> leave(p, k);
            case "kick" -> kick(p, k, a);
            case "promote" -> role(p, k, a, true);
            case "demote" -> role(p, k, a, false);
            case "transfer" -> transfer(p, k, a);
            case "disband" -> disband(p, k, a);
            case "info" -> info(p, k, a);
            case "list" -> list(p);
            case "sethome", "setspawn" -> sethome(p, k);
            case "home", "spawn" -> {
                if (!in(p, k)) break;
                if (k.home == null) Util.err(p, "Nincs beállított királyság spawn."); else pl.tele.teleport(p, k.home, "királyság spawn");
            }
            case "claim" -> claim(p, k);
            case "unclaim" -> unclaim(p, k);
            case "map" -> map(p, k);
            case "deposit" -> deposit(p, k, a);
            case "withdraw" -> withdraw(p, k, a);
            case "ally" -> ally(p, k, a);
            case "unally" -> unally(p, k, a);
            case "war" -> war(p, k, a, true);
            case "peace" -> war(p, k, a, false);
            default -> help(p);
        }
        return true;
    }

    private void help(Player p) {
        Util.send(p, "&6Királyság parancsok:");
        for (String h : List.of("create <név> [tag]", "invite <játékos>", "accept [név]", "leave", "kick <játékos>", "promote/demote <játékos>",
                "transfer <játékos>", "disband confirm", "info [név]", "list", "sethome", "spawn", "claim", "unclaim", "map",
                "deposit/withdraw <összeg>", "ally/unally <név>", "war/peace <név>", "/kc <üzenet> (királyság chat)"))
            Util.raw(p, " &e/k " + h);
    }

    private void create(Player p, Kingdoms.Kingdom k, String[] a) {
        if (k != null) { Util.err(p, "Már tagja vagy egy királyságnak."); return; }
        if (a.length < 2) { Util.err(p, "Használat: /k create <név> [tag]"); return; }
        String name = a[1];
        if (!name.matches("[A-Za-z0-9_]{3,16}")) { Util.err(p, "A név 3-16 karakter (betű, szám, _)."); return; }
        if (km.byName(name) != null) { Util.err(p, "Ez a név foglalt."); return; }
        String tag = a.length > 2 ? a[2].toUpperCase(Locale.ROOT) : name.substring(0, Math.min(3, name.length())).toUpperCase(Locale.ROOT);
        if (!tag.matches("[A-Z0-9]{2,4}")) { Util.err(p, "A tag 2-4 karakter."); return; }
        if (pl.inSpawn(p.getLocation())) { Util.err(p, "A spawnon nem alapíthatsz királyságot."); return; }
        if (km.at(p.getLocation()) != null) { Util.err(p, "Ez a terület már foglalt."); return; }
        double cost = pl.getConfig().getDouble("kingdoms.create-cost", 2000);
        if (!pl.eco.take(p.getUniqueId(), cost)) { Util.err(p, "Nincs elég pénzed: " + Util.money(cost)); return; }
        km.create(p, name, tag);
        Bukkit.broadcast(Util.comp("&6⚑ &e" + p.getName() + " &7megalapította a(z) &6" + name + " &7királyságot!"));
        Util.send(p, "&aA királyság spawnja a jelenlegi helyed. Bővítés: &e/k claim");
    }

    private void invite(Player p, Kingdoms.Kingdom k, String[] a) {
        if (!in(p, k)) return;
        if (!officer(p, k)) { Util.err(p, "Ehhez tiszt vagy uralkodó kell."); return; }
        if (a.length < 2) { Util.err(p, "Használat: /k invite <játékos>"); return; }
        Player t = Bukkit.getPlayerExact(a[1]);
        if (t == null) { Util.err(p, "A játékos nem online."); return; }
        if (km.of(t.getUniqueId()) != null) { Util.err(p, "Már tagja egy királyságnak."); return; }
        if (k.members.size() >= pl.getConfig().getInt("kingdoms.max-members", 20)) { Util.err(p, "A királyság megtelt."); return; }
        km.invites.put(t.getUniqueId(), new Kingdoms.Invite(k.name, System.currentTimeMillis() + 60000));
        Util.send(p, "&aMeghívó elküldve: &e" + t.getName());
        Util.send(t, "&e" + p.getName() + " &7meghívott a(z) &6" + k.name + " &7királyságba. &a/k accept " + k.name + " &7(60 mp)");
    }

    private void accept(Player p, Kingdoms.Kingdom k, String[] a) {
        if (k != null) { Util.err(p, "Már tagja vagy egy királyságnak."); return; }
        Kingdoms.Invite inv = km.invites.get(p.getUniqueId());
        if (inv == null || inv.expires() < System.currentTimeMillis() || (a.length > 1 && !inv.kingdom().equalsIgnoreCase(a[1]))) {
            Util.err(p, "Nincs érvényes meghívód."); return;
        }
        Kingdoms.Kingdom t = km.byName(inv.kingdom());
        km.invites.remove(p.getUniqueId());
        if (t == null) { Util.err(p, "A királyság már nem létezik."); return; }
        if (t.members.size() >= pl.getConfig().getInt("kingdoms.max-members", 20)) { Util.err(p, "A királyság megtelt."); return; }
        km.join(t, p.getUniqueId());
        t.broadcast("&e" + p.getName() + " &7csatlakozott a királysághoz!");
    }

    private void leave(Player p, Kingdoms.Kingdom k) {
        if (!in(p, k)) return;
        if (leader(p, k)) { Util.err(p, "Uralkodóként nem léphetsz ki: /k transfer vagy /k disband confirm"); return; }
        km.leave(k, p.getUniqueId());
        k.broadcast("&e" + p.getName() + " &7elhagyta a királyságot.");
        Util.send(p, "&aKiléptél.");
    }

    private void kick(Player p, Kingdoms.Kingdom k, String[] a) {
        if (!in(p, k)) return;
        if (!officer(p, k)) { Util.err(p, "Ehhez tiszt vagy uralkodó kell."); return; }
        UUID t = a.length > 1 ? member(k, a[1]) : null;
        if (t == null) { Util.err(p, "Használat: /k kick <tag>"); return; }
        if (k.members.get(t).ordinal() >= k.members.get(p.getUniqueId()).ordinal()) { Util.err(p, "Nem rúghatod ki."); return; }
        km.leave(k, t);
        k.broadcast("&e" + a[1] + " &7ki lett rúgva.");
        Player tp = Bukkit.getPlayer(t);
        if (tp != null) Util.send(tp, "&cKirúgtak a királyságból.");
    }

    private void role(Player p, Kingdoms.Kingdom k, String[] a, boolean up) {
        if (!in(p, k)) return;
        if (!leader(p, k)) { Util.err(p, "Csak az uralkodó állíthat rangot."); return; }
        UUID t = a.length > 1 ? member(k, a[1]) : null;
        if (t == null || t.equals(k.leader)) { Util.err(p, "Érvénytelen tag."); return; }
        k.members.put(t, up ? Kingdoms.Role.OFFICER : Kingdoms.Role.MEMBER);
        km.dirty = true;
        k.broadcast("&e" + a[1] + " &7új rangja: &6" + k.members.get(t).hu);
    }

    private void transfer(Player p, Kingdoms.Kingdom k, String[] a) {
        if (!in(p, k)) return;
        if (!leader(p, k)) { Util.err(p, "Csak az uralkodó adhatja át."); return; }
        UUID t = a.length > 1 ? member(k, a[1]) : null;
        if (t == null || t.equals(p.getUniqueId())) { Util.err(p, "Érvénytelen tag."); return; }
        k.members.put(p.getUniqueId(), Kingdoms.Role.OFFICER);
        k.members.put(t, Kingdoms.Role.LEADER);
        k.leader = t;
        km.dirty = true;
        k.broadcast("&6" + a[1] + " &7az új uralkodó!");
    }

    private void disband(Player p, Kingdoms.Kingdom k, String[] a) {
        if (!in(p, k)) return;
        if (!leader(p, k)) { Util.err(p, "Csak az uralkodó oszlathatja fel."); return; }
        if (a.length < 2 || !a[1].equalsIgnoreCase("confirm")) { Util.send(p, "&cBiztos? Írd: &e/k disband confirm"); return; }
        pl.eco.add(p.getUniqueId(), k.bank);
        km.disband(k);
        Bukkit.broadcast(Util.comp("&6⚑ &7A(z) &e" + k.name + " &7királyság feloszlott."));
    }

    private String name(UUID u) {
        String n = Bukkit.getOfflinePlayer(u).getName();
        return n == null ? "?" : n;
    }

    private void info(Player p, Kingdoms.Kingdom me, String[] a) {
        Kingdoms.Kingdom k = a.length > 1 ? km.byName(a[1]) : me;
        if (k == null) { Util.err(p, a.length > 1 ? "Nincs ilyen királyság." : "Nem vagy királyságban."); return; }
        Util.raw(p, "&6&m    &r &e" + k.name + " &7[" + k.tag + "] &6&m    ");
        Util.raw(p, "&7Uralkodó: &f" + name(k.leader));
        Util.raw(p, "&7Tagok (&f" + k.online() + "&7/&f" + k.members.size() + "&7): &f"
                + k.members.entrySet().stream().map(e -> name(e.getKey()) + (e.getValue() == Kingdoms.Role.MEMBER ? "" : " &8(" + e.getValue().hu + ")&f"))
                .collect(Collectors.joining(", ")));
        Util.raw(p, "&7Bank: &6" + Util.money(k.bank) + " &7| Terület: &f" + k.claims.size() + "&7/&f" + km.maxClaims(k) + " &7chunk");
        Util.raw(p, "&7Szövetséges: &b" + (k.allies.isEmpty() ? "-" : String.join(", ", k.allies)));
        Util.raw(p, "&7Háborúban: &c" + (k.enemies.isEmpty() ? "-" : String.join(", ", k.enemies)));
    }

    private void list(Player p) {
        Util.send(p, "&6Királyságok:");
        int i = 1;
        List<Kingdoms.Kingdom> l = new ArrayList<>(km.all());
        l.sort((x, y) -> y.members.size() - x.members.size());
        for (Kingdoms.Kingdom k : l.subList(0, Math.min(10, l.size())))
            Util.raw(p, "&e" + (i++) + ". &6" + k.name + " &7[" + k.tag + "] &8- &f" + k.members.size() + " tag, " + k.claims.size() + " chunk");
        if (l.isEmpty()) Util.raw(p, "&7Még nincs királyság. Alapíts egyet: &e/k create");
    }

    private void sethome(Player p, Kingdoms.Kingdom k) {
        if (!in(p, k)) return;
        if (!officer(p, k)) { Util.err(p, "Ehhez tiszt vagy uralkodó kell."); return; }
        if (km.at(p.getLocation()) != k) { Util.err(p, "Csak a királyság saját területén."); return; }
        k.home = p.getLocation();
        km.dirty = true;
        Util.send(p, "&aKirályság spawn beállítva.");
    }

    private void claim(Player p, Kingdoms.Kingdom k) {
        if (!in(p, k)) return;
        if (!officer(p, k)) { Util.err(p, "Ehhez tiszt vagy uralkodó kell."); return; }
        Location l = p.getLocation();
        String w = l.getWorld().getName();
        int cx = l.getBlockX() >> 4, cz = l.getBlockZ() >> 4;
        if (pl.inSpawn(new Location(l.getWorld(), cx * 16 + 8, 64, cz * 16 + 8)) || pl.inSpawn(l)) { Util.err(p, "A spawn közelében nem claimelhetsz."); return; }
        Kingdoms.Kingdom o = km.ownerOf(w, cx, cz);
        if (o != null) { Util.err(p, o == k ? "Ez már a tiétek." : "Ezt már elfoglalta: " + o.name); return; }
        if (k.claims.size() >= km.maxClaims(k)) { Util.err(p, "Elérted a claim limitet (" + km.maxClaims(k) + "). Több tag = több chunk."); return; }
        boolean adj = false;
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (km.ownerOf(w, cx + d[0], cz + d[1]) == k) adj = true;
        if (!adj) { Util.err(p, "Csak a határ melletti chunkot claimelheted."); return; }
        double cost = pl.getConfig().getDouble("kingdoms.claim-cost", 500);
        if (k.bank < cost) { Util.err(p, "A bankban nincs elég pénz (" + Util.money(cost) + "). /k deposit"); return; }
        k.bank -= cost;
        km.claim(k, w, cx, cz);
        k.broadcast("&e" + p.getName() + " &7claimelt egy chunkot (" + k.claims.size() + "/" + km.maxClaims(k) + ").");
    }

    private void unclaim(Player p, Kingdoms.Kingdom k) {
        if (!in(p, k)) return;
        if (!officer(p, k)) { Util.err(p, "Ehhez tiszt vagy uralkodó kell."); return; }
        Location l = p.getLocation();
        int cx = l.getBlockX() >> 4, cz = l.getBlockZ() >> 4;
        if (km.at(l) != k) { Util.err(p, "Ez nem a ti chunkotok."); return; }
        if (k.home != null && (k.home.getBlockX() >> 4) == cx && (k.home.getBlockZ() >> 4) == cz && k.home.getWorld().equals(l.getWorld())) {
            Util.err(p, "A spawn chunkot nem adhatod fel (előbb /k sethome máshol)."); return;
        }
        km.unclaim(k, l.getWorld().getName(), cx, cz);
        Util.send(p, "&aChunk feladva.");
    }

    private void map(Player p, Kingdoms.Kingdom me) {
        Location l = p.getLocation();
        int pcx = l.getBlockX() >> 4, pcz = l.getBlockZ() >> 4;
        String w = l.getWorld().getName();
        Util.raw(p, "&6&m   &r &eTérkép &6&m   ");
        for (int dz = -4; dz <= 4; dz++) {
            StringBuilder sb = new StringBuilder();
            for (int dx = -8; dx <= 8; dx++) {
                Kingdoms.Kingdom o = km.ownerOf(w, pcx + dx, pcz + dz);
                Location mid = new Location(l.getWorld(), (pcx + dx) * 16 + 8, 64, (pcz + dz) * 16 + 8);
                if (dx == 0 && dz == 0) sb.append("&f✚");
                else if (pl.inSpawn(mid)) sb.append("&b✦");
                else if (o == null) sb.append("&8·");
                else if (o == me) sb.append("&a█");
                else if (me != null && o.allies.contains(me.key())) sb.append("&b█");
                else if (me != null && o.enemies.contains(me.key())) sb.append("&c█");
                else sb.append("&e█");
            }
            Util.raw(p, sb.toString());
        }
        Util.raw(p, "&a█ &7saját  &b█ &7szövetséges  &c█ &7ellenség  &e█ &7más  &b✦ &7spawn  &f✚ &7te");
    }

    private void deposit(Player p, Kingdoms.Kingdom k, String[] a) {
        if (!in(p, k)) return;
        Double amt = a.length > 1 ? Util.num(a[1]) : null;
        if (amt == null || amt <= 0) { Util.err(p, "Használat: /k deposit <összeg>"); return; }
        if (!pl.eco.take(p.getUniqueId(), amt)) { Util.err(p, "Nincs elég pénzed."); return; }
        k.bank += amt;
        km.dirty = true;
        k.broadcast("&e" + p.getName() + " &7befizetett &6" + Util.money(amt) + "&7-t a bankba.");
    }

    private void withdraw(Player p, Kingdoms.Kingdom k, String[] a) {
        if (!in(p, k)) return;
        if (!officer(p, k)) { Util.err(p, "Ehhez tiszt vagy uralkodó kell."); return; }
        Double amt = a.length > 1 ? Util.num(a[1]) : null;
        if (amt == null || amt <= 0 || amt > k.bank) { Util.err(p, "Érvénytelen összeg (bank: " + Util.money(k.bank) + ")."); return; }
        k.bank -= amt;
        pl.eco.add(p.getUniqueId(), amt);
        km.dirty = true;
        k.broadcast("&e" + p.getName() + " &7kivett &6" + Util.money(amt) + "&7-t a bankból.");
    }

    private void ally(Player p, Kingdoms.Kingdom k, String[] a) {
        if (!in(p, k)) return;
        if (!officer(p, k)) { Util.err(p, "Ehhez tiszt vagy uralkodó kell."); return; }
        Kingdoms.Kingdom t = a.length > 1 ? km.byName(a[1]) : null;
        if (t == null || t == k) { Util.err(p, "Használat: /k ally <királyság>"); return; }
        if (k.allies.contains(t.key())) { Util.err(p, "Már szövetségesek vagytok."); return; }
        if (k.enemies.contains(t.key())) { Util.err(p, "Háborúban álltok. Előbb /k peace."); return; }
        Set<String> mine = km.allyReq.computeIfAbsent(k.key(), x -> new HashSet<>());
        if (mine.remove(t.key())) {
            k.allies.add(t.key());
            t.allies.add(k.key());
            km.dirty = true;
            Bukkit.broadcast(Util.comp("&b⚑ &e" + k.name + " &7és &e" + t.name + " &7szövetséget kötött!"));
        } else {
            km.allyReq.computeIfAbsent(t.key(), x -> new HashSet<>()).add(k.key());
            Util.send(p, "&aSzövetségi kérés elküldve.");
            t.broadcast("&6" + k.name + " &7szövetséget kér! Elfogadás: &a/k ally " + k.name);
        }
    }

    private void unally(Player p, Kingdoms.Kingdom k, String[] a) {
        if (!in(p, k)) return;
        if (!officer(p, k)) { Util.err(p, "Ehhez tiszt vagy uralkodó kell."); return; }
        Kingdoms.Kingdom t = a.length > 1 ? km.byName(a[1]) : null;
        if (t == null || !k.allies.contains(t.key())) { Util.err(p, "Nem vagytok szövetségesek."); return; }
        k.allies.remove(t.key());
        t.allies.remove(k.key());
        km.dirty = true;
        k.broadcast("&7A szövetség a(z) &e" + t.name + " &7királysággal megszűnt.");
        t.broadcast("&7A szövetség a(z) &e" + k.name + " &7királysággal megszűnt.");
    }

    private void war(Player p, Kingdoms.Kingdom k, String[] a, boolean declare) {
        if (!in(p, k)) return;
        if (!leader(p, k)) { Util.err(p, "Csak az uralkodó dönthet háborúról / békéről."); return; }
        Kingdoms.Kingdom t = a.length > 1 ? km.byName(a[1]) : null;
        if (t == null || t == k) { Util.err(p, "Használat: /k " + (declare ? "war" : "peace") + " <királyság>"); return; }
        if (declare) {
            if (k.allies.contains(t.key())) { Util.err(p, "Szövetségesnek nem üzenhetsz hadat."); return; }
            k.enemies.add(t.key());
            t.enemies.add(k.key());
            Bukkit.broadcast(Util.comp("&c⚔ &e" + k.name + " &7hadat üzent a(z) &e" + t.name + " &7királyságnak! &8(a területeken szabad az építés/bontás)"));
        } else {
            k.enemies.remove(t.key());
            t.enemies.remove(k.key());
            Bukkit.broadcast(Util.comp("&a☮ &e" + k.name + " &7és &e" + t.name + " &7békét kötött."));
        }
        km.dirty = true;
    }

    private void chat(Player p, Kingdoms.Kingdom k, String[] a) {
        if (!in(p, k)) return;
        if (a.length == 0) { Util.err(p, "Használat: /kc <üzenet>"); return; }
        String msg = "&8[&6KC&8] &e" + p.getName() + "&8: &f" + Util.join(a, 0);
        for (UUID u : k.members.keySet()) {
            Player t = Bukkit.getPlayer(u);
            if (t != null) Util.raw(t, msg);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (!c.getName().equalsIgnoreCase("kingdom")) return null;
        if (a.length == 1) return SUBS.stream().filter(x -> x.startsWith(a[0].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        if (a.length == 2) {
            switch (a[0].toLowerCase(Locale.ROOT)) {
                case "info", "accept", "ally", "unally", "war", "peace":
                    return km.all().stream().map(k -> k.name).collect(Collectors.toList());
                case "invite", "kick", "promote", "demote", "transfer":
                    return null;
                default:
                    return List.of();
            }
        }
        return List.of();
    }
}
