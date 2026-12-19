package com.ultimategroup;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /remove member <player> - team admin removes a member from the team. */
public final class RemoveCommand implements CommandExecutor, TabCompleter {

    private final TeamCommand teamCommand;

    public RemoveCommand(TeamCommand teamCommand) {
        this.teamCommand = teamCommand;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (a.length < 2 || !a[0].equalsIgnoreCase("member")) {
            p.sendMessage(TeamManager.err("Usage: /remove member <player name>"));
            return true;
        }
        teamCommand.removeMember(p, a[1]);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) out.add("member");
        String prefix = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return out;
    }
}
