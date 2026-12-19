package com.ultimategroup;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** One team: name, colour, admin (owner), members and an optional base. */
public final class Team {
    private final String name;
    private NamedTextColor color;
    private UUID owner;
    private final Set<UUID> members = new LinkedHashSet<>();
    private Location base;

    public Team(String name, NamedTextColor color, UUID owner) {
        this.name = name;
        this.color = color;
        this.owner = owner;
        this.members.add(owner);
    }

    public String name() { return name; }
    public NamedTextColor color() { return color; }
    public void color(NamedTextColor c) { this.color = c; }
    public UUID owner() { return owner; }
    public void owner(UUID o) { this.owner = o; }
    public Set<UUID> members() { return members; }
    public Location base() { return base; }
    public void base(Location b) { this.base = b; }
}
