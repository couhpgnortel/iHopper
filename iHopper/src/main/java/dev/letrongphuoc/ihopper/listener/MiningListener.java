package dev.letrongphuoc.ihopper.listener;

import dev.letrongphuoc.ihopper.iHopper;
import dev.letrongphuoc.ihopper.util.AutoSmeltUtil;
import dev.letrongphuoc.ihopper.config.ConfigManager;
import dev.letrongphuoc.ihopper.config.MineralDefinition;
import dev.letrongphuoc.ihopper.data.StorageManager;
import dev.letrongphuoc.ihopper.util.ExplosionUtil;
import dev.letrongphuoc.ihopper.util.MineralNameUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.block.Block;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class MiningListener implements Listener {

    private final iHopper plugin;
    private final Set<UUID> explosionGuardPlayers = new HashSet<>();
    private final Map<UUID, Long> explosionLastTriggerAt = new HashMap<>();

    public MiningListener(iHopper plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        ConfigManager configManager = plugin.getConfigManager();
        StorageManager storageManager = plugin.getStorageManager();
        if (!configManager.getMainConfig().getBoolean("settings.auto-store-on-mine", true)) {
            return;
        }

        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        if (!storageManager.isMineToStorageEnabled(playerId)) {
            return;
        }
        boolean mineNotifyEnabled = storageManager.isMineNotifyEnabled(playerId);
        boolean autoSmelt = isAutoSmeltEnabled(player);
        ExplosionContext explosionContext = resolveExplosionContext(player);
        Map<MineralDefinition, Long> mined = new LinkedHashMap<>();
        Iterator<Item> iterator = event.getItems().iterator();

        while (iterator.hasNext()) {
            Item droppedEntity = iterator.next();
            ItemStack stack = droppedEntity.getItemStack();
            Material sourceMaterial = stack.getType();
            Material storedMaterial = resolveStoredMaterial(sourceMaterial, autoSmelt);
            MineralDefinition mineral = resolveMineral(configManager, sourceMaterial, storedMaterial);
            if (mineral == null) {
                continue;
            }

            int stackAmount = stack.getAmount();
            if (stackAmount <= 0) {
                continue;
            }

            iterator.remove();
            droppedEntity.remove();
            mined.merge(mineral, (long) stackAmount, Long::sum);
        }

        boolean canTriggerExplosion = !explosionGuardPlayers.contains(playerId);
        if (canTriggerExplosion
                && explosionContext.enabled()
                && canTriggerExplosionNow(playerId, explosionContext.cooldownMs())
                && shouldTriggerExplosion(explosionContext.chance())) {
            explosionGuardPlayers.add(playerId);
            try {
                breakExplosionBlocks(
                        event.getBlock(),
                        player,
                        autoSmelt,
                        explosionContext.radius(),
                        explosionContext.maxBlocks()
                );
                markExplosionTriggeredNow(playerId);
                maybeCleanupExplosionCooldownMap();
            } finally {
                explosionGuardPlayers.remove(playerId);
            }
        }

        if (mined.isEmpty()) {
            return;
        }

        for (Map.Entry<MineralDefinition, Long> entry : mined.entrySet()) {
            MineralDefinition mineral = entry.getKey();
            long amount = entry.getValue();
            long accepted = storageManager.addStoredAmount(playerId, mineral.key(), amount);
            if (accepted == 0L) {
                continue;
            }

            if (mineNotifyEnabled) {
                long totalStored = storageManager.getStored(playerId, mineral.key());
                notifyStored(player, mineral, accepted, totalStored);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        StorageManager storageManager = plugin.getStorageManager();
        UUID playerId = player.getUniqueId();
        if (!storageManager.isAutoPickupEnabled(playerId)) {
            return;
        }
        boolean mineNotifyEnabled = storageManager.isMineNotifyEnabled(playerId);

        Item itemEntity = event.getItem();
        ItemStack stack = itemEntity.getItemStack();
        if (stack.getType().isAir() || stack.getAmount() <= 0) {
            return;
        }
        if (!plugin.getGuiManager().isVanillaStorageItem(stack)) {
            return;
        }

        MineralDefinition mineral = plugin.getConfigManager().getMineralByMaterial(stack.getType());
        if (mineral == null) {
            return;
        }

        int stackAmount = stack.getAmount();
        long accepted = storageManager.addStoredAmount(playerId, mineral.key(), stackAmount);
        if (accepted <= 0L) {
            return;
        }

        if (accepted >= stackAmount) {
            event.setCancelled(true);
            itemEntity.remove();
        } else {
            int leftover = (int) Math.max(1L, stackAmount - accepted);
            ItemStack updated = stack.clone();
            updated.setAmount(leftover);
            itemEntity.setItemStack(updated);
        }

        if (!mineNotifyEnabled) {
            return;
        }

        long totalStored = storageManager.getStored(playerId, mineral.key());
        notifyStored(player, mineral, accepted, totalStored);
    }

    private @NotNull ExplosionContext resolveExplosionContext(@NotNull Player player) {
        FileConfiguration config = plugin.getConfigManager().getMainConfig();
        if (!config.getBoolean("settings.explosion.enabled", true)) {
            return ExplosionContext.disabled();
        }

        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir() || !hand.getType().name().endsWith("_PICKAXE")) {
            return ExplosionContext.disabled();
        }

        ItemMeta meta = hand.getItemMeta();
        if (meta == null) {
            return ExplosionContext.disabled();
        }

        int level = ExplosionUtil.getExplosionLevel(plugin, meta);
        if (level <= 0 || !ExplosionUtil.hasConfiguredLevel(plugin, level)) {
            return ExplosionContext.disabled();
        }

        double chance = ExplosionUtil.getLevelChance(plugin, level);
        if (chance <= 0D) {
            return ExplosionContext.disabled();
        }

        int radius = ExplosionUtil.getLevelRadius(plugin, level);
        int maxBlocks = config.getInt("settings.explosion.max-blocks-per-trigger", 8);
        long cooldownMs = Math.max(0L, config.getLong("settings.explosion.cooldown-ms", 80L));
        return new ExplosionContext(chance, radius, maxBlocks, cooldownMs, true);
    }

    private boolean shouldTriggerExplosion(double chance) {
        return ThreadLocalRandom.current().nextDouble(100.0D) < chance;
    }

    private boolean canTriggerExplosionNow(@NotNull UUID playerId, long cooldownMs) {
        if (cooldownMs <= 0L) {
            return true;
        }
        Long last = explosionLastTriggerAt.get(playerId);
        if (last == null) {
            return true;
        }
        return System.currentTimeMillis() - last >= cooldownMs;
    }

    private void markExplosionTriggeredNow(@NotNull UUID playerId) {
        explosionLastTriggerAt.put(playerId, System.currentTimeMillis());
    }

    private void maybeCleanupExplosionCooldownMap() {
        if (explosionLastTriggerAt.size() < 2048) {
            return;
        }

        long now = System.currentTimeMillis();
        explosionLastTriggerAt.entrySet().removeIf(entry -> now - entry.getValue() > 600_000L);
    }

    private void breakExplosionBlocks(
            @NotNull Block center,
            @NotNull Player player,
            boolean autoSmelt,
            int radius,
            int maxBlocks
    ) {
        if (radius <= 0) {
            return;
        }
        if (maxBlocks == 0) {
            return;
        }

        int broken = 0;

        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x == 0 && z == 0) {
                    continue;
                }

                Block target = center.getRelative(x, 0, z);
                if (target.getType().isAir()) {
                    continue;
                }

                if (!shouldBreakWithExplosion(target, player, autoSmelt)) {
                    continue;
                }

                player.breakBlock(target);
                broken++;
                if (maxBlocks > 0 && broken >= maxBlocks) {
                    return;
                }
            }
        }
    }

    private boolean shouldBreakWithExplosion(@NotNull Block block, @NotNull Player player, boolean autoSmelt) {
        Collection<ItemStack> drops = block.getDrops(player.getInventory().getItemInMainHand(), player);
        if (drops.isEmpty()) {
            return false;
        }

        ConfigManager configManager = plugin.getConfigManager();
        for (ItemStack drop : drops) {
            if (drop.getAmount() <= 0) {
                continue;
            }

            Material sourceMaterial = drop.getType();
            Material storedMaterial = resolveStoredMaterial(sourceMaterial, autoSmelt);
            MineralDefinition mineral = resolveMineral(configManager, sourceMaterial, storedMaterial);
            if (mineral != null) {
                return true;
            }
        }
        return false;
    }

    private @NotNull Material resolveStoredMaterial(@NotNull Material sourceMaterial, boolean autoSmelt) {
        if (!autoSmelt) {
            return sourceMaterial;
        }

        Material smelted = resolveAutoSmeltMaterial(sourceMaterial);
        if (smelted == null) {
            return sourceMaterial;
        }
        return smelted;
    }

    private MineralDefinition resolveMineral(
            @NotNull ConfigManager configManager,
            @NotNull Material sourceMaterial,
            @NotNull Material storedMaterial
    ) {
        MineralDefinition mineral = configManager.getMineralByMaterial(storedMaterial);
        if (mineral == null && storedMaterial != sourceMaterial) {
            mineral = configManager.getMineralByMaterial(sourceMaterial);
        }
        return mineral;
    }

    private void notifyStored(
            @NotNull Player player,
            @NotNull MineralDefinition mineral,
            long amount,
            long stored
    ) {
        ConfigManager configManager = plugin.getConfigManager();
        FileConfiguration config = configManager.getMainConfig();
        String mode = config.getString("settings.mine-notify.mode", "actionbar")
                .toLowerCase(Locale.ROOT)
                .trim();

        Map<String, String> placeholders = buildPlaceholders(player, mineral, amount, stored);
        Map<String, Component> componentPlaceholders = buildComponentPlaceholders(mineral);

        switch (mode) {
            case "title" -> {
                Component title = configManager.messageComponent("events.mined.title", placeholders, componentPlaceholders);
                Component subtitle = configManager.messageComponent("events.mined.subtitle", placeholders, componentPlaceholders);
                showTitle(player, title, subtitle);
            }
            case "subtitle" -> {
                Component subtitle = configManager.messageComponent("events.mined.subtitle", placeholders, componentPlaceholders);
                showTitle(player, Component.empty(), subtitle);
            }
            case "none" -> {
            }
            default -> {
                Component actionbar = configManager.messageComponent("events.mined.actionbar", placeholders, componentPlaceholders);
                player.sendActionBar(actionbar);
            }
        }
    }

    private void showTitle(@NotNull Player player, @NotNull Component title, @NotNull Component subtitle) {
        FileConfiguration config = plugin.getConfigManager().getMainConfig();
        int fadeIn = Math.max(0, config.getInt("settings.mine-notify.title-times.fade-in", 5));
        int stay = Math.max(0, config.getInt("settings.mine-notify.title-times.stay", 35));
        int fadeOut = Math.max(0, config.getInt("settings.mine-notify.title-times.fade-out", 10));

        Title.Times times = Title.Times.times(
                Duration.ofMillis(fadeIn * 50L),
                Duration.ofMillis(stay * 50L),
                Duration.ofMillis(fadeOut * 50L)
        );
        player.showTitle(Title.title(title, subtitle, times));
    }

    private @NotNull Map<String, String> buildPlaceholders(
            @NotNull Player player,
            @NotNull MineralDefinition mineral,
            long amount,
            long stored
    ) {
        Map<String, String> placeholders = new HashMap<>();
        String mineralDisplay = mineral.customDisplayNameOrEmpty();
        String mineralPlain = MineralNameUtil.resolvePlainName(mineral);
        double money = amount * mineral.sellPrice();

        placeholders.put("player", player.getName());
        placeholders.put("key", mineral.key());
        placeholders.put("mineral", mineralDisplay);
        placeholders.put("mineral_plain", mineralPlain);
        placeholders.put("amount", plugin.getConfigManager().formatNumber(amount));
        placeholders.put("amount_raw", String.valueOf(amount));
        placeholders.put("stored", plugin.getConfigManager().formatNumber(stored));
        placeholders.put("stored_raw", String.valueOf(stored));
        placeholders.put("price", plugin.getConfigManager().formatNumber(mineral.sellPrice()));
        placeholders.put("price_raw", String.format(Locale.US, "%.2f", mineral.sellPrice()));
        placeholders.put("money", plugin.getConfigManager().formatNumber(money));
        placeholders.put("money_raw", String.format(Locale.US, "%.2f", money));

        return placeholders;
    }

    private @NotNull Map<String, Component> buildComponentPlaceholders(@NotNull MineralDefinition mineral) {
        return Map.of("mineral_plain", MineralNameUtil.resolvePlainComponent(mineral));
    }

    private boolean isAutoSmeltEnabled(@NotNull Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            return false;
        }

        ItemMeta meta = hand.getItemMeta();
        if (meta == null) {
            return false;
        }

        return AutoSmeltUtil.hasAutoSmeltTag(plugin, meta) || AutoSmeltUtil.hasAutoSmeltLore(plugin, meta);
    }

    private Material resolveAutoSmeltMaterial(@NotNull Material material) {
        return switch (material) {
            case RAW_IRON, IRON_ORE, DEEPSLATE_IRON_ORE -> Material.IRON_INGOT;
            case RAW_GOLD, GOLD_ORE, DEEPSLATE_GOLD_ORE, NETHER_GOLD_ORE -> Material.GOLD_INGOT;
            case RAW_COPPER, COPPER_ORE, DEEPSLATE_COPPER_ORE -> Material.COPPER_INGOT;
            case ANCIENT_DEBRIS -> Material.NETHERITE_SCRAP;
            default -> null;
        };
    }

    private record ExplosionContext(double chance, int radius, int maxBlocks, long cooldownMs, boolean enabled) {
        private static ExplosionContext disabled() {
            return new ExplosionContext(0D, 0, 0, 0L, false);
        }
    }

}
