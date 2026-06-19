package com.modforge.inferno;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

public final class InfernoGauntletsPlugin extends JavaPlugin implements Listener, CommandExecutor {
    private static final long PUNCH_COOLDOWN_MS = 4_500;
    private static final double WAVE_RANGE = 6.0;
    private static final double WAVE_WIDTH = 1.8;

    private NamespacedKey gauntletKey;
    private NamespacedKey recipeKey;
    private final Map<UUID, Long> cooldowns = new HashMap<>();

    @Override
    public void onEnable() {
        gauntletKey = new NamespacedKey(this, "inferno_gauntlets");
        recipeKey = new NamespacedKey(this, "inferno_gauntlets_recipe");

        Bukkit.getPluginManager().registerEvents(this, this);
        registerRecipe();

        if (getCommand("infernogauntlets") != null) {
            getCommand("infernogauntlets").setExecutor(this);
        }
    }

    @Override
    public void onDisable() {
        cooldowns.clear();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can receive Inferno Gauntlets.");
            return true;
        }

        player.getInventory().addItem(createGauntlets());
        player.sendMessage(ChatColor.RED + "Inferno Gauntlets added to your inventory.");
        return true;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }

        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        if (!isInfernoGauntlet(player.getInventory().getItemInMainHand())) {
            return;
        }

        event.setCancelled(true);
        long now = System.currentTimeMillis();
        long lastPunch = cooldowns.getOrDefault(player.getUniqueId(), 0L);
        long remaining = PUNCH_COOLDOWN_MS - (now - lastPunch);

        if (remaining > 0) {
            player.sendActionBar(ChatColor.RED + "Inferno punch recharging: " + String.format("%.1f", remaining / 1000.0) + "s");
            return;
        }

        cooldowns.put(player.getUniqueId(), now);
        fireWave(player);
    }

    private void fireWave(Player player) {
        Location origin = player.getEyeLocation();
        Vector direction = origin.getDirection().normalize();

        player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1.0f, 0.7f);

        for (double step = 1.0; step <= WAVE_RANGE; step += 0.5) {
            Location point = origin.clone().add(direction.clone().multiply(step));
            player.getWorld().spawnParticle(Particle.FLAME, point, 10, 0.22, 0.16, 0.22, 0.02);
            player.getWorld().spawnParticle(Particle.LAVA, point, 2, 0.12, 0.08, 0.12, 0.01);
        }

        for (Entity nearby : player.getNearbyEntities(WAVE_RANGE, WAVE_RANGE, WAVE_RANGE)) {
            if (!(nearby instanceof LivingEntity target) || target.equals(player)) {
                continue;
            }

            Vector toTarget = target.getLocation().toVector().subtract(player.getLocation().toVector());
            double forwardDistance = toTarget.dot(direction);
            if (forwardDistance < 0 || forwardDistance > WAVE_RANGE) {
                continue;
            }

            double sidewaysDistance = toTarget.subtract(direction.clone().multiply(forwardDistance)).length();
            if (sidewaysDistance > WAVE_WIDTH) {
                continue;
            }

            target.damage(7.0, player);
            target.setFireTicks(Math.max(target.getFireTicks(), 80));
            Vector lift = direction.clone().multiply(0.8).setY(0.55);
            target.setVelocity(lift);
        }

        player.sendActionBar(ChatColor.RED + "Inferno punch!");
    }

    private void registerRecipe() {
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, createGauntlets());
        recipe.shape("BFB", "LNL", "BFB");
        recipe.setIngredient('B', Material.BLAZE_ROD);
        recipe.setIngredient('F', Material.FIRE_CHARGE);
        recipe.setIngredient('L', Material.LAVA_BUCKET);
        recipe.setIngredient('N', Material.NETHERITE_SCRAP);
        Bukkit.addRecipe(recipe);
    }

    private ItemStack createGauntlets() {
        ItemStack item = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.RED + "" + ChatColor.BOLD + "Inferno Gauntlets");
        meta.setLore(java.util.List.of(
                ChatColor.GRAY + "Right-click to punch a wave of fire.",
                ChatColor.GRAY + "Ignites and launches enemies in front of you.",
                ChatColor.DARK_GRAY + "Craftable ModForge weapon"));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        meta.getPersistentDataContainer().set(gauntletKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isInfernoGauntlet(ItemStack item) {
        if (item == null || item.getType() != Material.BLAZE_ROD || !item.hasItemMeta()) {
            return false;
        }

        Byte marker = item.getItemMeta().getPersistentDataContainer().get(gauntletKey, PersistentDataType.BYTE);
        return marker != null && marker == (byte) 1;
    }
}
