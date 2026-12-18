package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class Tele implements Listener {
    private final KC pl;
    private final Map<UUID, BukkitTask> pending = new HashMap<>();
    private final Map<UUID, Location> start = new HashMap<>();
    private final Map<UUID, Location> back = new HashMap<>();

    public Tele(KC pl) { this.pl = pl; }

    public void teleport(Player p, Location dest, String what) {
        if (dest == null || dest.getWorld() == null) { Util.err(p, "A célpont nem elérhető."); return; }
        cancel(p, false);
        int w = pl.getConfig().getInt("teleport.warmup", 5);
        if (w <= 0 || p.hasPermission("kc.admin")) { go(p, dest); return; }
        Util.send(p, "&7Teleport ide: &e" + what + " &7– &f" + w + " mp&7. Ne mozogj!");
        start.put(p.getUniqueId(), p.getLocation());
        pending.put(p.getUniqueId(), Bukkit.getScheduler().runTaskLater(pl, () -> {
            pending.remove(p.getUniqueId());
            start.remove(p.getUniqueId());
            if (p.isOnline()) go(p, dest);
        }, w * 20L));
    }

    private void go(Player p, Location dest) {
        back.put(p.getUniqueId(), p.getLocation());
        p.teleport(dest);
    }

    public Location back(UUID u) { return back.get(u); }

    private void cancel(Player p, boolean notify) {
        BukkitTask t = pending.remove(p.getUniqueId());
        start.remove(p.getUniqueId());
        if (t != null) {
            t.cancel();
            if (notify) Util.err(p, "A teleportálás megszakadt.");
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!pending.containsKey(p.getUniqueId())) return;
        Location s = start.get(p.getUniqueId()), t = e.getTo();
        if (s == null || t == null) return;
        if (s.getBlockX() != t.getBlockX() || s.getBlockZ() != t.getBlockZ() || Math.abs(s.getBlockY() - t.getBlockY()) > 1)
            cancel(p, true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && pending.containsKey(p.getUniqueId())) cancel(p, true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        cancel(e.getPlayer(), false);
        back.remove(e.getPlayer().getUniqueId());
    }
}
