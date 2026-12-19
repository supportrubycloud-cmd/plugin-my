package com.ultimategroup;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class TeamCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of(
            "create", "invite", "accept", "deny", "leave", "remove", "base", "home", "info", "help");

    private final UltimateGroup plugin;
    private final TeamManager tm;

    public TeamCommand(UltimateGroup plugin, TeamManager tm) {
        this.plugin = plugin;
        this.tm = tm;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (a.length == 0) {
            help(p);
            return true;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "create" -> create(p, a);
            case "invite" -> invite(p, a);
            case "accept" -> accept(p, a);
            case "deny" -> deny(p, a);
            case "leave" -> leave(p, a);
            case "remove" -> {
                if (a.length < 2) p.sendMessage(TeamManager.err("Usage: /team remove <player name>"));
                else removeMember(p, a[1]);
            }
            case "base" -> base(p, a);
            case "home" -> home(p);
            case "info" -> teamInfo(p, a);
            default -> help(p);
        }
        return true;
    }

    // ---------------------------------------------------------------- help

    private void help(Player p) {
        p.sendMessage(Component.text("===== UltimateGroup Help =====", NamedTextColor.GOLD));
        line(p, "/team create <team name>", "Create a team (needs a Team Token in your inventory)");
        line(p, "/team invite <team name> <player name>", "Invite a player (team admin only)");
        line(p, "/team accept <team name>", "Accept an invite");
        line(p, "/team deny <team name>", "Decline an invite");
        line(p, "/team leave <team name>", "Leave your team");
        line(p, "/remove member <player name>", "Remove a member from your team (team admin only)");
        line(p, "/team base", "Set your team base where you stand (team admin only)");
        line(p, "/team base remove", "Delete the team base (team admin only)");
        line(p, "/team home", "Teleport to your team base");
        line(p, "/team info [team name]", "Show team details");
        line(p, "/back", "Go back to the place where you died");
        p.sendMessage(Component.text("Craft the Team Token: 4 Diamond + 1 Iron Block (shapeless, crafting table).", NamedTextColor.GRAY));
    }

    private void line(Player p, String cmd, String desc) {
        p.sendMessage(Component.text(cmd, NamedTextColor.YELLOW).append(Component.text(" - " + desc, NamedTextColor.GRAY)));
    }

    // ---------------------------------------------------------------- create

    private void create(Player p, String[] a) {
        if (a.length < 2) {
            p.sendMessage(TeamManager.err("Usage: /team create <team name>"));
            return;
        }
        String name = a[1];
        Team cur = tm.teamOf(p.getUniqueId());
        if (cur != null) {
            p.sendMessage(TeamManager.err("You are already in a team (" + cur.name() + "). Leave it first."));
            return;
        }
        if (!name.matches("[A-Za-z0-9_]{2,12}")) {
            p.sendMessage(TeamManager.err("Team name must be 2-12 characters: letters, numbers or _ only."));
            return;
        }
        if (tm.getTeam(name) != null) {
            p.sendMessage(TeamManager.err("A team named '" + name + "' already exists."));
            return;
        }
        if (!plugin.hasToken(p)) {
            p.sendMessage(TeamManager.err("You need a Team Token in your inventory. Craft it with 4 Diamond + 1 Iron Block."));
            return;
        }
        plugin.consumeToken(p);
        Team t = tm.createTeam(p, name);
        Bukkit.broadcast(Component.text(p.getName() + " created the team ", NamedTextColor.GRAY)
                .append(Component.text("[" + t.name() + "]", t.color())));
        p.sendMessage(TeamManager.ok("Team '" + t.name() + "' created! You are the team admin."));
    }

    // ---------------------------------------------------------------- invite / accept / deny

    private void invite(Player p, String[] a) {
        if (a.length < 3) {
            p.sendMessage(TeamManager.err("Usage: /team invite <team name> <player name>"));
            return;
        }
        Team t = tm.getTeam(a[1]);
        if (t == null) {
            p.sendMessage(TeamManager.err("Team '" + a[1] + "' does not exist."));
            return;
        }
        if (tm.teamOf(p.getUniqueId()) != t) {
            p.sendMessage(TeamManager.err("You are not a member of team '" + t.name() + "'."));
            return;
        }
        if (!t.owner().equals(p.getUniqueId())) {
            p.sendMessage(TeamManager.err("Only the team admin can invite players."));
            return;
        }
        Player target = Bukkit.getPlayerExact(a[2]);
        if (target == null) {
            p.sendMessage(TeamManager.err("Player '" + a[2] + "' is not online."));
            return;
        }
        if (target.getUniqueId().equals(p.getUniqueId())) {
            p.sendMessage(TeamManager.err("You can't invite yourself."));
            return;
        }
        Team targetTeam = tm.teamOf(target.getUniqueId());
        if (targetTeam != null) {
            p.sendMessage(TeamManager.err(target.getName() + " is already in a team (" + targetTeam.name() + ")."));
            return;
        }
        tm.addInvite(target.getUniqueId(), t);
        p.sendMessage(TeamManager.ok("Invite sent to " + target.getName() + "."));
        target.sendMessage(Component.text("[UltimateGroup] ", NamedTextColor.DARK_GRAY)
                .append(Component.text(p.getName() + " invited you to team ", NamedTextColor.YELLOW))
                .append(Component.text("[" + t.name() + "] ", t.color()))
                .append(Component.text("[ACCEPT]", NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.runCommand("/team accept " + t.name())))
                .append(Component.text(" "))
                .append(Component.text("[DENY]", NamedTextColor.RED)
                        .clickEvent(ClickEvent.runCommand("/team deny " + t.name()))));
    }

    private void accept(Player p, String[] a) {
        if (a.length < 2) {
            p.sendMessage(TeamManager.err("Usage: /team accept <team name>"));
            return;
        }
        Team t = tm.getTeam(a[1]);
        if (t == null) {
            p.sendMessage(TeamManager.err("Team '" + a[1] + "' does not exist anymore."));
            return;
        }
        Team cur = tm.teamOf(p.getUniqueId());
        if (cur != null) {
            p.sendMessage(TeamManager.err("You are already in a team (" + cur.name() + ")."));
            return;
        }
        if (!tm.consumeInvite(p.getUniqueId(), t)) {
            p.sendMessage(TeamManager.err("You have no valid invite from team '" + t.name() + "'."));
            return;
        }
        tm.addMember(t, p);
        tm.broadcastTeam(t, TeamManager.ok(p.getName() + " joined the team!"));
    }

    private void deny(Player p, String[] a) {
        if (a.length < 2) {
            p.sendMessage(TeamManager.err("Usage: /team deny <team name>"));
            return;
        }
        Team t = tm.getTeam(a[1]);
        if (t == null || !tm.consumeInvite(p.getUniqueId(), t)) {
            p.sendMessage(TeamManager.err("You have no invite from '" + a[1] + "'."));
            return;
        }
        p.sendMessage(TeamManager.info("Invite declined."));
        Player admin = Bukkit.getPlayer(t.owner());
        if (admin != null) admin.sendMessage(TeamManager.info(p.getName() + " declined your invite."));
    }

    // ---------------------------------------------------------------- leave / remove

    private void leave(Player p, String[] a) {
        Team mine = tm.teamOf(p.getUniqueId());
        if (mine == null) {
            p.sendMessage(TeamManager.err("You are not in a team."));
            return;
        }
        if (a.length < 2) {
            p.sendMessage(TeamManager.err("Usage: /team leave <team name>"));
            return;
        }
        if (!mine.name().equalsIgnoreCase(a[1])) {
            p.sendMessage(TeamManager.err("You are not a member of team '" + a[1] + "'. Your team is '" + mine.name() + "'."));
            return;
        }
        tm.removeMember(mine, p.getUniqueId());
        p.sendMessage(TeamManager.ok("You left team '" + mine.name() + "'."));
        tm.broadcastTeam(mine, TeamManager.info(p.getName() + " left the team."));
    }

    /** Used by /team remove <player> and /remove member <player>. */
    public void removeMember(Player admin, String targetName) {
        Team t = tm.teamOf(admin.getUniqueId());
        if (t == null) {
            admin.sendMessage(TeamManager.err("You are not in a team."));
            return;
        }
        if (!t.owner().equals(admin.getUniqueId())) {
            admin.sendMessage(TeamManager.err("Only the team admin can remove members."));
            return;
        }
        UUID target = null;
        for (UUID u : t.members()) {
            if (TeamManager.nameOf(u).equalsIgnoreCase(targetName)) {
                target = u;
                break;
            }
        }
        if (target == null) {
            admin.sendMessage(TeamManager.err("'" + targetName + "' is not in your team."));
            return;
        }
        if (target.equals(admin.getUniqueId())) {
            admin.sendMessage(TeamManager.err("You can't remove yourself. Use /team leave " + t.name() + "."));
            return;
        }
        tm.removeMember(t, target);
        admin.sendMessage(TeamManager.ok(targetName + " was removed from the team."));
        Player removed = Bukkit.getPlayer(target);
        if (removed != null) removed.sendMessage(TeamManager.err("You were removed from team '" + t.name() + "'."));
        tm.broadcastTeam(t, TeamManager.info(targetName + " was removed from the team."));
    }

    // ---------------------------------------------------------------- base / home

    private void base(Player p, String[] a) {
        Team t = tm.teamOf(p.getUniqueId());
        if (t == null) {
            p.sendMessage(TeamManager.err("You are not in a team."));
            return;
        }
        if (!t.owner().equals(p.getUniqueId())) {
            p.sendMessage(TeamManager.err("Only the team admin can set or remove the base."));
            return;
        }
        if (a.length >= 2 && a[1].equalsIgnoreCase("remove")) {
            if (t.base() == null) {
                p.sendMessage(TeamManager.err("Your team has no base."));
                return;
            }
            t.base(null);
            tm.save();
            tm.broadcastTeam(t, TeamManager.info("Team base removed."));
            return;
        }
        t.base(p.getLocation());
        tm.save();
        tm.broadcastTeam(t, TeamManager.ok("Team base set by " + p.getName() + ". Use /team home to teleport."));
    }

    private void home(Player p) {
        Team t = tm.teamOf(p.getUniqueId());
        if (t == null) {
            p.sendMessage(TeamManager.err("You are not in a team."));
            return;
        }
        Location base = t.base();
        if (base == null || base.getWorld() == null) {
            p.sendMessage(TeamManager.err("Your team has no base. The admin can set one with /team base."));
            return;
        }
        p.teleportAsync(base);
        p.sendMessage(TeamManager.ok("Teleporting to team base..."));
    }

    // ---------------------------------------------------------------- info

    private void teamInfo(Player p, String[] a) {
        Team t = a.length >= 2 ? tm.getTeam(a[1]) : tm.teamOf(p.getUniqueId());
        if (t == null) {
            p.sendMessage(TeamManager.err(a.length >= 2 ? "Team '" + a[1] + "' does not exist." : "You are not in a team."));
            return;
        }
        p.sendMessage(Component.text("Team ", NamedTextColor.GRAY).append(Component.text(t.name(), t.color())));
        p.sendMessage(Component.text("Admin: ", NamedTextColor.GRAY).append(Component.text(TeamManager.nameOf(t.owner()), NamedTextColor.WHITE)));
        for (UUID u : t.members()) {
            p.sendMessage(Component.text(" - " + TeamManager.nameOf(u) + "  " + tm.hearts(u) + " \u2764",
                    Bukkit.getPlayer(u) != null ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY));
        }
        p.sendMessage(Component.text("Base: " + (t.base() == null ? "not set" : "set"), NamedTextColor.GRAY));
    }

    // ---------------------------------------------------------------- tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        if (!(sender instanceof Player p)) return out;
        if (a.length == 1) {
            out.addAll(SUBS);
        } else if (a.length == 2) {
            switch (a[0].toLowerCase(Locale.ROOT)) {
                case "invite", "leave" -> {
                    Team mine = tm.teamOf(p.getUniqueId());
                    if (mine != null) out.add(mine.name());
                }
                case "accept", "deny", "info" -> out.addAll(tm.teamNames());
                case "base" -> out.add("remove");
                case "remove" -> {
                    Team mine = tm.teamOf(p.getUniqueId());
                    if (mine != null) for (UUID u : mine.members()) out.add(TeamManager.nameOf(u));
                }
                default -> {
                }
            }
        } else if (a.length == 3 && a[0].equalsIgnoreCase("invite")) {
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (tm.teamOf(o.getUniqueId()) == null) out.add(o.getName());
            }
        }
        String prefix = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return out;
    }
}
