package com.ultimategroup;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class UltimateGroup extends JavaPlugin {

    private TeamManager manager;
    private NamespacedKey tokenKey;
    private NamespacedKey recipeKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        tokenKey = new NamespacedKey(this, "team_token");
        recipeKey = new NamespacedKey(this, "team_token_recipe");

        manager = new TeamManager(this);
        manager.clearScoreboardTeams();
        manager.load();
        manager.refreshAll();

        registerRecipe();

        TeamCommand teamCommand = new TeamCommand(this, manager);
        getCommand("team").setExecutor(teamCommand);
        getCommand("team").setTabCompleter(teamCommand);
        getCommand("remove").setExecutor(new RemoveCommand(teamCommand));
        getCommand("remove").setTabCompleter(new RemoveCommand(teamCommand));
        getCommand("back").setExecutor(new BackCommand(manager));

        getServer().getPluginManager().registerEvents(new GroupListener(this, manager), this);
        getLogger().info("UltimateGroup enabled.");
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.save();
            manager.clearScoreboardTeams();
        }
        if (recipeKey != null) Bukkit.removeRecipe(recipeKey);
    }

    public NamespacedKey recipeKey() {
        return recipeKey;
    }

    // ---------------------------------------------------------------- Team Token item + recipe

    public ItemStack createToken() {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Team Creation Token", NamedTextColor.AQUA, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Keep this in your inventory and run", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("/team create <team name>", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(tokenKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isToken(ItemStack item) {
        if (item == null || item.getType() != Material.NETHER_STAR || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(tokenKey, PersistentDataType.BYTE);
    }

    public boolean hasToken(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (isToken(it)) return true;
        }
        return false;
    }

    /** Takes one token out of the player's inventory. Returns false if there is none. */
    public boolean consumeToken(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (isToken(it)) {
                if (it.getAmount() > 1) {
                    ItemStack rest = it.clone();
                    rest.setAmount(it.getAmount() - 1);
                    inv.setItem(i, rest);
                } else {
                    inv.setItem(i, null);
                }
                return true;
            }
        }
        return false;
    }

    private void registerRecipe() {
        Bukkit.removeRecipe(recipeKey);
        ShapelessRecipe recipe = new ShapelessRecipe(recipeKey, createToken());
        recipe.addIngredient(4, Material.DIAMOND);
        recipe.addIngredient(1, Material.IRON_BLOCK);
        Bukkit.addRecipe(recipe);
    }
}
