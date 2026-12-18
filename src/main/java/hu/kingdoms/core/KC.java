package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class KC extends JavaPlugin {
    public static final String PREFIX = "&8[&6Kingdoms&8] &7";

    public Eco eco;
    public Ranks ranks;
    public Kingdoms kingdoms;
    public Shop shop;
    public Auction auction;
    public Tele tele;
    public Board board;
    public Cmds cmds;

    public final Set<UUID> bypass = new HashSet<>();
    public final Set<UUID> god = new HashSet<>();
    public final Set<UUID> vanished = new HashSet<>();

    private File spawnFile;
    private YamlConfiguration spawnY;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "shop.yml").exists()) saveResource("shop.yml", false);
        spawnFile = new File(getDataFolder(), "spawn.yml");
        spawnY = YamlConfiguration.loadConfiguration(spawnFile);

        eco = new Eco(this);
        ranks = new Ranks(this);
        kingdoms = new Kingdoms(this);
        tele = new Tele(this);
        shop = new Shop(this);
        auction = new Auction(this);
        board = new Board(this);
        cmds = new Cmds(this);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(tele, this);
        pm.registerEvents(new Guard(this), this);
        pm.registerEvents(new Events(this), this);
        pm.registerEvents(shop, this);
        pm.registerEvents(auction, this);

        for (String n : List.of("spawn", "setspawn", "buildspawn", "sethome", "home", "delhome", "homes", "tpa", "tpaccept",
                "tpdeny", "back", "rtp", "balance", "pay", "baltop", "eco", "fly", "heal", "god", "vanish", "invsee",
                "bypass", "broadcast", "kadmin")) reg(n, cmds);
        KingdomCmd kcmd = new KingdomCmd(this);
        reg("kingdom", kcmd);
        reg("kchat", kcmd);
        reg("rank", new RankCmd(this));
        reg("shop", shop);
        reg("sell", shop);
        reg("ah", auction);

        Bukkit.getScheduler().runTaskTimer(this, this::flushAll, 20L * 60, 20L * 60);
        auction.startTask();
        getLogger().info("KingdomsCore elindult.");
    }

    @Override
    public void onDisable() {
        flushAll();
    }

    public void flushAll() {
        if (eco != null) eco.flush();
        if (ranks != null) ranks.flush();
        if (kingdoms != null) kingdoms.flush();
        if (auction != null) auction.flush();
        if (cmds != null) cmds.flush();
    }

    private void reg(String name, Object exec) {
        PluginCommand c = getCommand(name);
        if (c == null) {
            getLogger().warning("Hiányzó parancs a plugin.yml-ben: " + name);
            return;
        }
        c.setExecutor((CommandExecutor) exec);
        if (exec instanceof TabCompleter t) c.setTabCompleter(t);
    }

    public Location spawn() {
        Location l = spawnY.getLocation("loc");
        return l != null ? l : getServer().getWorlds().get(0).getSpawnLocation();
    }

    public void setSpawn(Location l) {
        spawnY.set("loc", l);
        try {
            spawnY.save(spawnFile);
        } catch (IOException e) {
            getLogger().warning(e.getMessage());
        }
    }

    public boolean inSpawn(Location l) {
        Location s = spawn();
        if (l == null || s == null || l.getWorld() == null || !l.getWorld().equals(s.getWorld())) return false;
        double r = getConfig().getDouble("spawn.protection-radius", 64);
        double dx = l.getX() - s.getX(), dz = l.getZ() - s.getZ();
        return dx * dx + dz * dz <= r * r;
    }
}
