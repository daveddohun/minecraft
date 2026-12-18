package hu.kingdoms.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.*;

public class Board {
    private final KC pl;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    public Board(KC pl) {
        this.pl = pl;
        if (pl.getConfig().getBoolean("scoreboard.enabled", true))
            Bukkit.getScheduler().runTaskTimer(pl, this::tick, 40L, 40L);
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) update(p);
    }

    public void remove(Player p) {
        boards.remove(p.getUniqueId());
        if (Bukkit.getScoreboardManager() != null) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    private void update(Player p) {
        Scoreboard sb = boards.get(p.getUniqueId());
        Objective o;
        if (sb == null) {
            sb = Bukkit.getScoreboardManager().getNewScoreboard();
            o = sb.registerNewObjective("kc", Criteria.DUMMY, Util.comp(pl.getConfig().getString("scoreboard.title", "&6&lKINGDOMS")));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            boards.put(p.getUniqueId(), sb);
            p.setScoreboard(sb);
        } else o = sb.getObjective("kc");
        if (o == null) return;
        for (String e : new ArrayList<>(sb.getEntries())) sb.resetScores(e);
        UUID id = p.getUniqueId();
        Kingdoms.Kingdom k = pl.kingdoms.of(id);
        List<String> lines = new ArrayList<>();
        lines.add("&0");
        lines.add("&fRang: &e" + pl.ranks.rankOf(id));
        lines.add("&fPénz: &a" + Util.money(pl.eco.get(id)));
        lines.add("&fKirályság: &b" + (k == null ? "Nincs" : k.name));
        if (k != null) lines.add("&fBank: &6" + Util.money(k.bank));
        lines.add("&1");
        lines.add("&fOnline: &a" + Bukkit.getOnlinePlayers().size());
        lines.add("&2");
        lines.add("&7" + pl.getConfig().getString("server-ip", ""));
        int score = lines.size();
        for (String l : lines) o.getScore(Util.c(l)).setScore(score--);
    }
}
