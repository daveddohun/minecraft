package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.*;

@SuppressWarnings("deprecation")
public class RankCmd implements CommandExecutor, TabCompleter {
    private final KC pl;

    public RankCmd(KC pl) { this.pl = pl; }

    private void help(CommandSender s) {
        Util.send(s, "&6Rang parancsok:");
        for (String h : List.of("/rank list", "/rank set <játékos> <rang>", "/rank info [játékos]", "/rank create <név> <prefix>",
                "/rank delete <név>", "/rank prefix <rang> <prefix> &8(szóköz: _)", "/rank addperm <rang> <perm>",
                "/rank delperm <rang> <perm>", "/rank inherit <rang> <szülő|none>", "/rank perms <rang>"))
            Util.raw(s, "&e" + h);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 0) { help(s); return true; }
        Ranks r = pl.ranks;
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "list" -> {
                Util.send(s, "&6Rangok:");
                for (String n : r.names()) Util.raw(s, " &e" + n + " &8- " + r.prefixOfRank(n) + "&7példa");
            }
            case "set" -> {
                if (a.length < 3) { Util.err(s, "Használat: /rank set <játékos> <rang>"); return true; }
                OfflinePlayer t = Bukkit.getPlayerExact(a[1]) != null ? Bukkit.getPlayerExact(a[1]) : Bukkit.getOfflinePlayer(a[1]);
                if (!t.isOnline() && !t.hasPlayedBefore()) { Util.err(s, "Ismeretlen játékos."); return true; }
                if (!r.exists(a[2])) { Util.err(s, "Nincs ilyen rang. /rank list"); return true; }
                r.setRank(t.getUniqueId(), a[2]);
                Util.send(s, "&e" + a[1] + " &7rangja: &a" + a[2].toLowerCase(Locale.ROOT));
            }
            case "info" -> {
                OfflinePlayer t = a.length > 1 ? Bukkit.getOfflinePlayer(a[1]) : (s instanceof org.bukkit.entity.Player p ? p : null);
                if (t == null) { Util.err(s, "Adj meg egy játékost."); return true; }
                Util.send(s, "&e" + t.getName() + " &7rangja: &a" + r.rankOf(t.getUniqueId()));
            }
            case "create" -> {
                if (a.length < 3) { Util.err(s, "Használat: /rank create <név> <prefix>"); return true; }
                String err = r.create(a[1], a[2].replace('_', ' '));
                if (err != null) Util.err(s, err); else Util.send(s, "&aRang létrehozva.");
            }
            case "delete" -> {
                if (a.length < 2 || !r.delete(a[1])) Util.err(s, "Nem törölhető / nem létezik.");
                else Util.send(s, "&aRang törölve.");
            }
            case "prefix" -> {
                if (a.length < 3 || !r.exists(a[1])) { Util.err(s, "Használat: /rank prefix <rang> <prefix>"); return true; }
                r.setPrefix(a[1], a[2].replace('_', ' '));
                Util.send(s, "&aPrefix frissítve.");
            }
            case "addperm", "delperm" -> {
                if (a.length < 3 || !r.exists(a[1])) { Util.err(s, "Használat: /rank addperm <rang> <perm>"); return true; }
                r.editPerm(a[1], a[2], a[0].equalsIgnoreCase("addperm"));
                Util.send(s, "&aMódosítva.");
            }
            case "inherit" -> {
                if (a.length < 3 || !r.exists(a[1]) || (!a[2].equalsIgnoreCase("none") && !r.exists(a[2]))) {
                    Util.err(s, "Használat: /rank inherit <rang> <szülő|none>"); return true;
                }
                r.setInherits(a[1], a[2].equalsIgnoreCase("none") ? null : a[2]);
                Util.send(s, "&aÖröklés beállítva.");
            }
            case "perms" -> {
                if (a.length < 2 || !r.exists(a[1])) { Util.err(s, "Nincs ilyen rang."); return true; }
                Util.send(s, "&e" + a[1] + " &7jogai: &f" + String.join("&7, &f", r.perms(a[1])));
            }
            default -> help(s);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) return List.of("list", "set", "info", "create", "delete", "prefix", "addperm", "delperm", "inherit", "perms");
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (a.length == 3 && sub.equals("set")) return pl.ranks.names();
        if (a.length == 2 && List.of("delete", "prefix", "addperm", "delperm", "inherit", "perms").contains(sub)) return pl.ranks.names();
        return null;
    }
}
