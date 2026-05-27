package dev.letrongphuoc.ihopper.util;

import dev.letrongphuoc.ihopper.iHopper;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public final class ExplosionUtil {

    private ExplosionUtil() {
    }

    public static int getExplosionLevel(@NotNull iHopper plugin, @NotNull ItemMeta meta) {
        Integer tagged = meta.getPersistentDataContainer().get(
                new NamespacedKey(plugin, "explosion_level"),
                PersistentDataType.INTEGER
        );
        if (tagged != null && tagged > 0 && hasConfiguredLevel(plugin, tagged)) {
            return tagged;
        }

        FileConfiguration config = plugin.getConfigManager().getMainConfig();
        if (!config.getBoolean("settings.explosion.detect-by-lore", true)) {
            return 0;
        }

        List<Component> lore = meta.lore();
        if (lore == null || lore.isEmpty()) {
            return 0;
        }

        List<Integer> levels = getConfiguredLevels(plugin);
        for (int index = levels.size() - 1; index >= 0; index--) {
            int level = levels.get(index);
            if (LoreMatcherUtil.containsAnyLine(lore, buildDetectionTargets(plugin, level))) {
                return level;
            }
        }

        return 0;
    }

    public static void setExplosionLevelTag(@NotNull iHopper plugin, @NotNull ItemMeta meta, int level) {
        PersistentDataContainer container = meta.getPersistentDataContainer();
        NamespacedKey key = new NamespacedKey(plugin, "explosion_level");
        if (level <= 0) {
            container.remove(key);
            return;
        }
        container.set(key, PersistentDataType.INTEGER, level);
    }

    public static void appendConfiguredLore(@NotNull iHopper plugin, @NotNull ItemMeta meta, int level) {
        List<String> configuredLore = configuredDisplayLore(plugin, level);
        if (configuredLore.isEmpty()) {
            configuredLore = List.of("&6Explosion " + level);
        }

        LoreMatcherUtil.appendConfiguredLore(meta, configuredLore);
    }

    public static void removeConfiguredLore(@NotNull iHopper plugin, @NotNull ItemMeta meta) {
        List<Component> current = meta.lore();
        if (current == null || current.isEmpty()) {
            return;
        }

        List<Component> updated = new ArrayList<>(current);
        List<String> currentPlain = LoreMatcherUtil.normalizeComponentLines(updated);

        boolean removedBlock = false;
        for (int level : getConfiguredLevels(plugin)) {
            List<String> block = LoreMatcherUtil.normalizeConfiguredLines(configuredDisplayLore(plugin, level));
            if (block.isEmpty()) {
                continue;
            }
            if (LoreMatcherUtil.removeRepeatedBlock(updated, currentPlain, block)) {
                removedBlock = true;
            }
        }

        if (!removedBlock) {
            LoreMatcherUtil.removeMatchingLines(updated, buildAllDetectionTargets(plugin));
        }

        meta.lore(updated);
    }

    public static boolean hasConfiguredLevel(@NotNull iHopper plugin, int level) {
        if (level <= 0) {
            return false;
        }
        return plugin.getConfigManager().getMainConfig()
                .isConfigurationSection("settings.explosion.levels." + level);
    }

    public static @NotNull List<Integer> getConfiguredLevels(@NotNull iHopper plugin) {
        ConfigurationSection section = plugin.getConfigManager().getMainConfig()
                .getConfigurationSection("settings.explosion.levels");
        if (section == null) {
            return List.of();
        }

        List<Integer> levels = new ArrayList<>();
        for (String key : section.getKeys(false)) {
            try {
                int level = Integer.parseInt(key);
                if (level > 0) {
                    levels.add(level);
                }
            } catch (NumberFormatException ignored) {
            }
        }

        levels.sort(Integer::compareTo);
        return levels;
    }

    public static double getLevelChance(@NotNull iHopper plugin, int level) {
        double chance = plugin.getConfigManager().getMainConfig()
                .getDouble("settings.explosion.levels." + level + ".chance", 0D);
        return Math.max(0D, Math.min(100D, chance));
    }

    public static int getLevelRadius(@NotNull iHopper plugin, int level) {
        int radius = plugin.getConfigManager().getMainConfig()
                .getInt("settings.explosion.levels." + level + ".radius", 1);
        return Math.max(1, radius);
    }

    private static @NotNull LoreMatcherUtil.DetectionTargets buildAllDetectionTargets(@NotNull iHopper plugin) {
        List<String> exact = new ArrayList<>();
        List<String> relaxed = new ArrayList<>();
        for (int level : getConfiguredLevels(plugin)) {
            LoreMatcherUtil.DetectionTargets perLevel = buildDetectionTargets(plugin, level);
            exact.addAll(perLevel.exact());
            relaxed.addAll(perLevel.relaxed());
        }
        return new LoreMatcherUtil.DetectionTargets(exact, relaxed);
    }

    private static @NotNull LoreMatcherUtil.DetectionTargets buildDetectionTargets(
            @NotNull iHopper plugin,
            int level
    ) {
        return LoreMatcherUtil.buildDetectionTargets(detectionLorePlainList(plugin, level));
    }

    private static @NotNull List<String> detectionLorePlainList(@NotNull iHopper plugin, int level) {
        List<String> configured = configuredDetectionLore(plugin, level);
        if (configured.isEmpty()) {
            configured = configuredDisplayLore(plugin, level);
        }
        return LoreMatcherUtil.normalizeConfiguredLines(configured);
    }

    private static @NotNull List<String> configuredDisplayLore(@NotNull iHopper plugin, int level) {
        return plugin.getConfigManager().getMainConfig()
                .getStringList("settings.explosion.levels." + level + ".lore");
    }

    private static @NotNull List<String> configuredDetectionLore(@NotNull iHopper plugin, int level) {
        return plugin.getConfigManager().getMainConfig()
                .getStringList("settings.explosion.levels." + level + ".detection-lore");
    }
}
