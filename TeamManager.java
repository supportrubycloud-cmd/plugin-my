package com.ultimategroup;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Holds all teams, hearts, invites and death locations. Also keeps the scoreboard (nametag/tab) in sync. */
public final class TeamManager {

    /** Every team gets a different colour from this list (least-used colour is picked first). */
    public static final List<NamedTextColor> COLORS = List.of(
            NamedTextColor.RED, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.YELLOW,
            NamedTextColor.GOLD, NamedTextColor.AQUA, NamedTextColor.LIGHT_PURPLE, NamedTextColor.DARK_RED,
            NamedTextColor.DARK_GREEN, NamedTextColor.DARK_AQUA, NamedTextColor.DARK_PURPLE,
            NamedTextColor.DARK_BLUE, NamedTextColor.GRAY, NamedTextColor.DARK_GRAY);

    private static final String SB_PREFIX = "ug_";

    private final UltimateGroup plugin;
    private final File file;
    private final Map<String, Team> teams = new LinkedHashMap<>();
    private final Map<UUID, Team> byPlayer = new HashMap<>();
    private final Map<UUID, Integer> hearts = new HashMap<>();
    private final Map<UUID, Map<String, Long>> invites = new HashMap<>();
    private final Map<UUID, Location> deaths = new HashMap<>();

    public TeamManager(UltimateGroup plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    // ---------------------------------------------------------------- messages

    public static Component err(String s) {
        return Component.text("[UltimateGroup] ", NamedTextColor.DARK_GRAY).append(Component.text(s, NamedTextColor.RED));
    }

    public static Component ok(String s) {
        return Component.text("[UltimateGroup] ", NamedTextColor.DARK_GRAY).append(Component.text(s, NamedTextColor.GREEN));
    }

    public static Component info(String s) {
        return Component.text("[UltimateGroup] ", NamedTextColor.DARK_GRAY).append(Component.text(s, NamedTextColor.YELLOW));
    }

    // ---------------------------------------------------------------- lookup

    public Team getTeam(String name) {
        return name == null ? null : teams.get(name.toLowerCase(Locale.ROOT));
    }

    public Team teamOf(UUID player) {
        return byPlayer.get(player);
    }

    public boolean sameTeam(UUID a, UUID b) {
        Team ta = byPlayer.get(a);
        return ta != null && ta == byPlayer.get(b);
    }

    public List<String> teamNames() {
        List<String> out = new ArrayList<>();
        for (Team t : teams.values()) out.add(t.name());
        return out;
    }

    public static String nameOf(UUID u) {
        String n = Bukkit.getOfflinePlayer(u).getName();
        return n == null ? u.toString().substring(0, 8) : n;
    }

    // ---------------------------------------------------------------- team operations

    private NamedTextColor pickColor() {
        Map<NamedTextColor, Integer> used = new HashMap<>();
        for (Team t : teams.values()) used.merge(t.color(), 1, Integer::sum);
        NamedTextColor best = COLORS.get(0);
        int bestCount = Integer.MAX_VALUE;
        for (NamedTextColor c : COLORS) {
            int n = used.getOrDefault(c, 0);
            if (n < bestCount) {
                best = c;
                bestCount = n;
            }
        }
        return best;
    }

    public Team createTeam(Player owner, String name) {
        Team t = new Team(name, pickColor(), owner.getUniqueId());
        teams.put(name.toLowerCase(Locale.ROOT), t);
        byPlayer.put(owner.getUniqueId(), t);
        refreshScoreboard(t);
        save();
        return t;
    }

    public void addMember(Team t, Player p) {
        t.members().add(p.getUniqueId());
        byPlayer.put(p.getUniqueId(), t);
        refreshScoreboard(t);
        save();
    }

    /** Removes a member. If the admin leaves, the next member becomes admin; an empty team is deleted. */
    public void removeMember(Team t, UUID u) {
        t.members().remove(u);
        byPlayer.remove(u);
        Player p = Bukkit.getPlayer(u);
        if (p != null) p.playerListName(null);
        if (t.members().isEmpty()) {
            disband(t);
            return;
        }
        if (t.owner().equals(u)) {
            t.owner(t.members().iterator().next());
            broadcastTeam(t, info(nameOf(t.owner()) + " is now the team admin."));
        }
        refreshScoreboard(t);
        save();
    }

    public void disband(Team t) {
        for (UUID u : new ArrayList<>(t.members())) {
            byPlayer.remove(u);
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.playerListName(null);
        }
        org.bukkit.scoreboard.Team st = mainBoard().getTeam(sbId(t));
        if (st != null) st.unregister();
        teams.remove(t.name().toLowerCase(Locale.ROOT));
        save();
    }

    public void broadcastTeam(Team t, Component c) {
        for (UUID u : t.members()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.sendMessage(c);
        }
    }

    // ---------------------------------------------------------------- invites

    public void addInvite(UUID target, Team t) {
        long expire = System.currentTimeMillis() + plugin.getConfig().getLong("invite-expire-seconds", 120) * 1000L;
        invites.computeIfAbsent(target, k -> new HashMap<>()).put(t.name().toLowerCase(Locale.ROOT), expire);
    }

    public boolean consumeInvite(UUID target, Team t) {
        Map<String, Long> m = invites.get(target);
        if (m == null) return false;
        Long expire = m.remove(t.name().toLowerCase(Locale.ROOT));
        return expire != null && expire >= System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- scoreboard (nametag + tab)

    private Scoreboard mainBoard() {
        return Bukkit.getScoreboardManager().getMainScoreboard();
    }

    private static String sbId(Team t) {
        return SB_PREFIX + Integer.toHexString(t.name().toLowerCase(Locale.ROOT).hashCode());
    }

    public void refreshScoreboard(Team t) {
        Scoreboard sb = mainBoard();
        String id = sbId(t);
        org.bukkit.scoreboard.Team st = sb.getTeam(id);
        if (st == null) st = sb.registerNewTeam(id);
        st.color(t.color());
        st.prefix(Component.text("[" + t.name() + "] ", t.color()));

        Set<String> wanted = new HashSet<>();
        for (UUID u : t.members()) {
            String n = Bukkit.getOfflinePlayer(u).getName();
            if (n != null) {
                wanted.add(n);
                st.addEntry(n);
            }
            Player p = Bukkit.getPlayer(u);
            if (p != null) {
                p.playerListName(Component.text("[" + t.name() + "] ", t.color())
                        .append(Component.text(p.getName(), t.color())));
            }
        }
        for (String entry : new ArrayList<>(st.getEntries())) {
            if (!wanted.contains(entry)) st.removeEntry(entry);
        }
    }

    public void refreshAll() {
        for (Team t : teams.values()) refreshScoreboard(t);
    }

    public void clearScoreboardTeams() {
        for (org.bukkit.scoreboard.Team st : new ArrayList<>(mainBoard().getTeams())) {
            if (st.getName().startsWith(SB_PREFIX)) st.unregister();
        }
    }

    // ---------------------------------------------------------------- hearts

    public int hearts(UUID u) {
        return hearts.getOrDefault(u, plugin.getConfig().getInt("hearts.start", 10));
    }

    public void setHearts(UUID u, int value) {
        int min = plugin.getConfig().getInt("hearts.min", 1);
        int max = plugin.getConfig().getInt("hearts.max", 20);
        hearts.put(u, Math.max(min, Math.min(max, value)));
        Player p = Bukkit.getPlayer(u);
        if (p != null) applyHearts(p);
    }

    public void applyHearts(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        if (a == null) return;
        double max = hearts(p.getUniqueId()) * 2.0;
        a.setBaseValue(max);
        if (!p.isDead() && p.getHealth() > max) p.setHealth(max);
    }

    /**
     * A player was killed by another player: every member of the victim's team loses one heart,
     * the killer gains one heart, and the result is announced to everyone.
     */
    public void handleKill(Player killer, Player victim) {
        Team vt = teamOf(victim.getUniqueId());
        Team kt = teamOf(killer.getUniqueId());

        Set<UUID> losers = new LinkedHashSet<>();
        if (vt != null) losers.addAll(vt.members());
        else losers.add(victim.getUniqueId());
        for (UUID u : losers) setHearts(u, hearts(u) - 1);
        setHearts(killer.getUniqueId(), hearts(killer.getUniqueId()) + 1);
        save();

        Component line1 = tag(killer, kt)
                .append(Component.text(" killed ", NamedTextColor.GRAY))
                .append(tag(victim, vt));
        String who = vt != null ? "Team " + vt.name() : victim.getName();
        Component line2 = Component.text(who + " lost 1 heart each. ", NamedTextColor.RED)
                .append(Component.text(victim.getName() + ": " + hearts(victim.getUniqueId()) + " \u2764", NamedTextColor.RED))
                .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                .append(Component.text(killer.getName() + ": " + hearts(killer.getUniqueId()) + " \u2764", NamedTextColor.GREEN));
        Bukkit.broadcast(line1);
        Bukkit.broadcast(line2);
    }

    private Component tag(Player p, Team t) {
        if (t == null) return Component.text(p.getName(), NamedTextColor.GRAY);
        return Component.text("[" + t.name() + "] " + p.getName(), t.color());
    }

    // ---------------------------------------------------------------- /back

    public void setDeath(UUID u, Location l) {
        deaths.put(u, l);
    }

    public Location takeDeath(UUID u) {
        return deaths.remove(u);
    }

    // ---------------------------------------------------------------- persistence

    public void load() {
        teams.clear();
        byPlayer.clear();
        hearts.clear();
        if (!file.exists()) return;
        YamlConfiguration c = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection ts = c.getConfigurationSection("teams");
        if (ts != null) {
            for (String key : ts.getKeys(false)) {
                ConfigurationSection s = ts.getConfigurationSection(key);
                if (s == null) continue;
                String name = s.getString("name", key);
                NamedTextColor color = NamedTextColor.NAMES.value(s.getString("color", "red"));
                if (color == null) color = NamedTextColor.RED;
                UUID owner;
                try {
                    owner = UUID.fromString(s.getString("owner", ""));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                Team t = new Team(name, color, owner);
                for (String m : s.getStringList("members")) {
                    try {
                        t.members().add(UUID.fromString(m));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                Location base = s.getLocation("base");
                if (base != null && base.getWorld() != null) t.base(base);
                teams.put(name.toLowerCase(Locale.ROOT), t);
                for (UUID u : t.members()) byPlayer.put(u, t);
            }
        }
        ConfigurationSection hs = c.getConfigurationSection("hearts");
        if (hs != null) {
            for (String key : hs.getKeys(false)) {
                try {
                    hearts.put(UUID.fromString(key), hs.getInt(key));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    public void save() {
        YamlConfiguration c = new YamlConfiguration();
        for (Map.Entry<String, Team> e : teams.entrySet()) {
            Team t = e.getValue();
            String p = "teams." + e.getKey() + ".";
            c.set(p + "name", t.name());
            c.set(p + "color", NamedTextColor.NAMES.key(t.color()));
            c.set(p + "owner", t.owner().toString());
            List<String> ms = new ArrayList<>();
            for (UUID u : t.members()) ms.add(u.toString());
            c.set(p + "members", ms);
            if (t.base() != null) c.set(p + "base", t.base());
        }
        for (Map.Entry<UUID, Integer> e : hearts.entrySet()) {
            c.set("hearts." + e.getKey(), e.getValue());
        }
        try {
            plugin.getDataFolder().mkdirs();
            c.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save data.yml: " + ex.getMessage());
        }
    }
}
