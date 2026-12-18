package hu.kingdoms.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class Eco {
    private final KC pl;
    private final File file;
    private final YamlConfiguration y;
    private boolean dirty;

    public Eco(KC pl) {
        this.pl = pl;
        file = new File(pl.getDataFolder(), "economy.yml");
        y = YamlConfiguration.loadConfiguration(file);
    }

    public double get(UUID u) {
        return y.getDouble("bal." + u, pl.getConfig().getDouble("economy.start-balance", 1000));
    }

    public void set(UUID u, double v) {
        y.set("bal." + u, Math.max(0, Math.round(v * 100) / 100.0));
        dirty = true;
    }

    public void add(UUID u, double v) { set(u, get(u) + v); }

    public boolean take(UUID u, double v) {
        if (get(u) + 0.0001 < v) return false;
        set(u, get(u) - v);
        return true;
    }

    public List<Map.Entry<UUID, Double>> top(int n) {
        List<Map.Entry<UUID, Double>> l = new ArrayList<>();
        ConfigurationSection s = y.getConfigurationSection("bal");
        if (s != null) for (String k : s.getKeys(false)) {
            try {
                l.add(Map.entry(UUID.fromString(k), s.getDouble(k)));
            } catch (IllegalArgumentException ignored) {}
        }
        l.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return l.subList(0, Math.min(n, l.size()));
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
