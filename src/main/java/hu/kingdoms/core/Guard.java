package hu.kingdoms.core;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.block.Action;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class Guard implements Listener {
    private final KC pl;
    private final Map<UUID, Long> warn = new HashMap<>();
    private final Map<UUID, String> lastZone = new HashMap<>();

    public Guard(KC pl) { this.pl = pl; }

    private boolean denied(Player p, Location l, boolean interactOnly) {
        if (pl.bypass.contains(p.getUniqueId())) return false;
        if (pl.inSpawn(l)) return true;
        Kingdoms.Kingdom owner = pl.kingdoms.at(l);
        if (owner == null) return !pl.getConfig().getBoolean("wilderness.build", true);
        Kingdoms.Kingdom mine = pl.kingdoms.of(p.getUniqueId());
        if (mine == null) return true;
        if (mine == owner) return false;
        if (owner.enemies.contains(mine.key())) return false;
        return !(interactOnly && owner.allies.contains(mine.key()));
    }

    private void warn(Player p) {
        long now = System.currentTimeMillis();
        if (now - warn.getOrDefault(p.getUniqueId(), 0L) > 1500) {
            warn.put(p.getUniqueId(), now);
            p.sendActionBar(Util.comp("&cEzt a területet nem módosíthatod!"));
        }
    }

    private boolean protectedArea(Location l) {
        return pl.inSpawn(l) || pl.kingdoms.at(l) != null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation(), false)) { e.setCancelled(true); warn(e.getPlayer()); }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation(), false)) { e.setCancelled(true); warn(e.getPlayer()); }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        Player p = e.getPlayer();
        if (e.getAction() == Action.PHYSICAL) {
            if (b.getType() == Material.FARMLAND && denied(p, b.getLocation(), true)) e.setCancelled(true);
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (pl.inSpawn(b.getLocation())) {
            if (!pl.bypass.contains(p.getUniqueId()) && b.getState() instanceof Container) { e.setCancelled(true); warn(p); }
            return;
        }
        if (denied(p, b.getLocation(), true)) { e.setCancelled(true); warn(p); }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Entity en = e.getRightClicked();
        if ((en instanceof Hanging || en instanceof ArmorStand) && denied(e.getPlayer(), en.getLocation(), true)) {
            e.setCancelled(true);
            warn(e.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation(), false)) { e.setCancelled(true); warn(e.getPlayer()); }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (denied(e.getPlayer(), e.getBlock().getLocation(), false)) { e.setCancelled(true); warn(e.getPlayer()); }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        if (e.getRemover() instanceof Player p && denied(p, e.getEntity().getLocation(), false)) { e.setCancelled(true); warn(p); }
    }

    private Player shooter(Entity d) {
        if (d instanceof Player p) return p;
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onHit(EntityDamageByEntityEvent e) {
        Player dmg = shooter(e.getDamager());
        if (dmg == null) return;
        Entity v = e.getEntity();
        if (v instanceof Player victim) {
            if (victim.equals(dmg)) return;
            if (pl.inSpawn(victim.getLocation()) && !pl.getConfig().getBoolean("spawn.pvp", false)) { e.setCancelled(true); return; }
            Kingdoms.Kingdom a = pl.kingdoms.of(dmg.getUniqueId()), b = pl.kingdoms.of(victim.getUniqueId());
            if (a != null && a == b && !pl.getConfig().getBoolean("kingdoms.friendly-fire", false)) e.setCancelled(true);
            else if (a != null && b != null && a != b && a.allies.contains(b.key())
                    && !pl.getConfig().getBoolean("kingdoms.ally-friendly-fire", false)) e.setCancelled(true);
        } else if (v instanceof ArmorStand || v instanceof Hanging) {
            if (denied(dmg, v.getLocation(), false)) { e.setCancelled(true); warn(dmg); }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID) return;
        if (pl.god.contains(p.getUniqueId())) { e.setCancelled(true); return; }
        if (pl.getConfig().getBoolean("spawn.invincible", true) && pl.inSpawn(p.getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && pl.inSpawn(p.getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawnMob(CreatureSpawnEvent e) {
        if (e.getEntity() instanceof Monster && pl.inSpawn(e.getLocation())
                && e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        boolean claims = pl.getConfig().getBoolean("kingdoms.explosions", false);
        e.blockList().removeIf(b -> pl.inSpawn(b.getLocation()) || (!claims && pl.kingdoms.at(b.getLocation()) != null));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        boolean claims = pl.getConfig().getBoolean("kingdoms.explosions", false);
        e.blockList().removeIf(b -> pl.inSpawn(b.getLocation()) || (!claims && pl.kingdoms.at(b.getLocation()) != null));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (protectedArea(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        Location l = e.getBlock().getLocation();
        if (e.getCause() == BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL) {
            if (e.getPlayer() != null && denied(e.getPlayer(), l, false)) e.setCancelled(true);
        } else if (protectedArea(l)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMobGrief(EntityChangeBlockEvent e) {
        EntityType t = e.getEntityType();
        if ((t == EntityType.ENDERMAN || t == EntityType.SILVERFISH || t == EntityType.RAVAGER)
                && protectedArea(e.getBlock().getLocation())) e.setCancelled(true);
    }

    private String zone(Player p, Location l) {
        if (pl.inSpawn(l)) return "&b✦ &lSPAWN &7(védett)";
        Kingdoms.Kingdom o = pl.kingdoms.at(l);
        if (o == null) return "&7Vadon";
        Kingdoms.Kingdom m = pl.kingdoms.of(p.getUniqueId());
        String col = o == m ? "&a" : (m != null && o.allies.contains(m.key())) ? "&b"
                : (m != null && o.enemies.contains(m.key())) ? "&c" : "&e";
        return col + "⚑ " + o.name + " &7[" + o.tag + "]";
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Location f = e.getFrom(), t = e.getTo();
        if (t == null) return;
        if (f.getWorld() == t.getWorld() && (f.getBlockX() >> 4) == (t.getBlockX() >> 4)
                && (f.getBlockZ() >> 4) == (t.getBlockZ() >> 4)) return;
        Player p = e.getPlayer();
        String z = zone(p, t);
        if (z.equals(lastZone.get(p.getUniqueId()))) return;
        lastZone.put(p.getUniqueId(), z);
        p.sendActionBar(Util.comp(z));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastZone.remove(e.getPlayer().getUniqueId());
        warn.remove(e.getPlayer().getUniqueId());
    }
}
