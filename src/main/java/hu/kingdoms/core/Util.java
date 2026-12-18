package hu.kingdoms.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class Util {
    private Util() {}

    public static String c(String s) { return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s); }

    public static Component comp(String s) { return LegacyComponentSerializer.legacySection().deserialize(c(s)); }

    public static void send(CommandSender to, String msg) { to.sendMessage(c(KC.PREFIX + msg)); }

    public static void raw(CommandSender to, String msg) { to.sendMessage(c(msg)); }

    public static void err(CommandSender to, String msg) { to.sendMessage(c(KC.PREFIX + "&c" + msg)); }

    public static String money(double d) {
        String s = (d == Math.floor(d)) ? String.format(Locale.US, "%,d", (long) d) : String.format(Locale.US, "%,.2f", d);
        return s.replace(',', ' ') + " $";
    }

    public static String nice(Material m) { return m.name().toLowerCase(Locale.ROOT).replace('_', ' '); }

    public static ItemStack item(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(c(name));
        if (lore.length > 0) {
            List<String> l = new ArrayList<>();
            for (String s : lore) l.add(c(s));
            meta.setLore(l);
        }
        it.setItemMeta(meta);
        return it;
    }

    public static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        long h = s / 3600, m = (s % 3600) / 60;
        return h > 0 ? h + "ó " + m + "p" : m + "p";
    }

    public static Double num(String s) {
        try {
            double d = Double.parseDouble(s.replace(',', '.'));
            if (Double.isNaN(d) || Double.isInfinite(d)) return null;
            return d;
        } catch (Exception e) {
            return null;
        }
    }

    public static String join(String[] a, int from) { return String.join(" ", Arrays.copyOfRange(a, from, a.length)); }
}
