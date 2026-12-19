package com.ultimategroup;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /back - teleport to the place where you last died. */
public final class BackCommand implements CommandExecutor {

    private final TeamManager tm;

    public BackCommand(TeamManager tm) {
        this.tm = tm;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        Location loc = tm.takeDeath(p.getUniqueId());
        if (loc == null || loc.getWorld() == null) {
            p.sendMessage(TeamManager.err("No death location saved."));
            return true;
        }
        p.teleportAsync(loc);
        p.sendMessage(TeamManager.ok("Teleported to where you died."));
        return true;
    }
}
