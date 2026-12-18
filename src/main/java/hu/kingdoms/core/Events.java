package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

@SuppressWarnings("deprecation")
public class Events implements Listener {
    private final KC pl;

    public Events(KC pl) { this.pl = pl; }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        pl.ranks.apply(p);
        e.joinMessage(Util.comp("&8[&a+&8] " + pl.ranks.prefixOf(p.getUniqueId()) + p.getName()));
        if (!p.hasPlayedBefore()) {
            p.teleport(pl.spawn());
            p.getInventory().addItem(new ItemStack(Material.BREAD, 16), new ItemStack(Material.STONE_SWORD),
                    new ItemStack(Material.STONE_PICKAXE), new ItemStack(Material.STONE_AXE));
            Bukkit.broadcast(Util.comp("&6✦ &e" + p.getName() + " &7először csatlakozott a szerverhez! Üdv!"));
            Util.raw(p, "&6Üdv a szerveren! &7Kezdéshez: &e/kingdom create <név> &7| &e/shop &7| &e/ah &7| &e/rtp");
        } else if (pl.getConfig().getBoolean("spawn.teleport-on-join", false)) {
            p.teleport(pl.spawn());
        }
        if (!p.hasPermission("kc.mod")) {
            for (UUID u : pl.vanished) {
                Player v = Bukkit.getPlayer(u);
                if (v != null) p.hidePlayer(pl, v);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        e.quitMessage(Util.comp("&8[&c-&8] " + pl.ranks.prefixOf(p.getUniqueId()) + p.getName()));
        pl.ranks.remove(p);
        pl.vanished.remove(p.getUniqueId());
        pl.god.remove(p.getUniqueId());
        pl.bypass.remove(p.getUniqueId());
        pl.board.remove(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        Kingdoms.Kingdom k = pl.kingdoms.of(p.getUniqueId());
        String tag = k == null ? "" : "&8[&e" + k.tag + "&8] ";
        String head = Util.c(tag + pl.ranks.prefixOf(p.getUniqueId())).replace("%", "%%");
        e.setFormat(head + "%1$s" + ChatColor.DARK_GRAY + " » " + ChatColor.WHITE + "%2$s");
        if (p.hasPermission("kc.chatcolor")) e.setMessage(Util.c(e.getMessage()));
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        if (e.isBedSpawn() || e.isAnchorSpawn()) return;
        Kingdoms.Kingdom k = pl.kingdoms.of(e.getPlayer().getUniqueId());
        if (k != null && k.home != null && pl.getConfig().getBoolean("kingdoms.respawn-at-home", true))
            e.setRespawnLocation(k.home);
        else e.setRespawnLocation(pl.spawn());
    }
}
