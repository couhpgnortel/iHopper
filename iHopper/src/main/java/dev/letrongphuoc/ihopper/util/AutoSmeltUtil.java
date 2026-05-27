package dev.letrongphuoc.ihopper.util;

import dev.letrongphuoc.ihopper.iHopper;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public final class AutoSmeltUtil {

    private AutoSmeltUtil() {
    }

    public static boolean hasAutoSmeltTag(@NotNull iHopper plugin, @NotNull ItemMeta meta) {
        Byte value = meta.getPersistentDataContainer().get(
                new NamespacedKey(plugin, "autosmelt"),
                PersistentDataType.BYTE
        );
        return value != null && value > 0;
    }

    public static void setAutoSmeltTag(@NotNull iHopper plugin, @NotNull ItemMeta meta, boolean enabled) {
        PersistentDataContainer container = meta.getPersistentDataContainer();
        NamespacedKey key = new NamespacedKey(plugin, "autosmelt");
        if (enabled) {
            container.set(key, PersistentDataType.BYTE, (byte) 1);
        } else {
            container.remove(key);
        }
    }

    public static boolean hasGlowAddedTag(@NotNull iHopper plugin, @NotNull ItemMeta meta) {
        Byte value = meta.getPersistentDataContainer().get(
                new NamespacedKey(plugin, "autosmelt_glow"),
                PersistentDataType.BYTE
        );
        return value != null && value > 0;
    }

    public static void setGlowAddedTag(@NotNull iHopper plugin, @NotNull ItemMeta meta, boolean enabled) {
        PersistentDataContainer container = meta.getPersistentDataContainer();
        NamespacedKey key = new NamespacedKey(plugin, "autosmelt_glow");
        if (enabled) {
            container.set(key, PersistentDataType.BYTE, (byte) 1);
        } else {
            container.remove(key);
        }
    }

    public static boolean hasAutoSmeltLore(@NotNull iHopper plugin, @NotNull ItemMeta meta) {
        FileConfiguration config = plugin.getConfigManager().getMainConfig();
        if (!config.getBoolean("settings.autosmelt.detect-by-lore", true)) {
            return false;
        }

        List<Component> lore = meta.lore();
        if (lore == null || lore.isEmpty()) {
            return false;
        }

        LoreMatcherUtil.DetectionTargets targets = buildDetectionTargets(plugin);
        return LoreMatcherUtil.containsAnyLine(lore, targets);
    }

    public static void appendConfiguredLore(@NotNull iHopper plugin, @NotNull ItemMeta meta) {
        List<String> configuredLore = configuredDisplayLore(plugin);
        if (configuredLore.isEmpty()) {
            configuredLore = List.of("&6Autosmelt");
        }

        LoreMatcherUtil.appendConfiguredLore(meta, configuredLore);
    }

    public static void removeConfiguredLore(@NotNull iHopper plugin, @NotNull ItemMeta meta) {
        List<Component> current = meta.lore();
        if (current == null || current.isEmpty()) {
            return;
        }

        List<String> configuredDisplay = configuredDisplayLore(plugin);
        if (configuredDisplay.isEmpty()) {
            return;
        }
        List<String> block = LoreMatcherUtil.normalizeConfiguredLines(configuredDisplay);
        if (block.isEmpty()) {
            return;
        }

        List<String> currentPlain = LoreMatcherUtil.normalizeComponentLines(current);
        List<Component> updated = new ArrayList<>(current);
        boolean removedBlock = LoreMatcherUtil.removeRepeatedBlock(updated, currentPlain, block);
        if (!removedBlock) {
            LoreMatcherUtil.removeMatchingLines(updated, buildDetectionTargets(plugin));
        }

        meta.lore(updated);
    }

    private static @NotNull List<String> detectionLorePlainList(@NotNull iHopper plugin) {
        List<String> configured = configuredDetectionLore(plugin);
        if (configured.isEmpty()) {
            configured = configuredDisplayLore(plugin);
        }
        return LoreMatcherUtil.normalizeConfiguredLines(configured);
    }

    private static @NotNull List<String> configuredDisplayLore(@NotNull iHopper plugin) {
        return plugin.getConfigManager().getMainConfig().getStringList("settings.autosmelt.lore");
    }

    private static @NotNull List<String> configuredDetectionLore(@NotNull iHopper plugin) {
        return plugin.getConfigManager().getMainConfig().getStringList("settings.autosmelt.detection-lore");
    }

    private static @NotNull LoreMatcherUtil.DetectionTargets buildDetectionTargets(@NotNull iHopper plugin) {
        return LoreMatcherUtil.buildDetectionTargets(detectionLorePlainList(plugin));
    }
}
