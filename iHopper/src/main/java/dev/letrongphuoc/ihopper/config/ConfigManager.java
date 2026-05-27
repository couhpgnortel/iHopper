package dev.letrongphuoc.ihopper.config;

import dev.letrongphuoc.ihopper.iHopper;
import dev.letrongphuoc.ihopper.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ConfigManager {

    private final iHopper plugin;
    private final Map<String, MineralDefinition> minerals = new LinkedHashMap<>();
    private final Map<Material, MineralDefinition> mineralsByMaterial = new EnumMap<>(Material.class);
    private final Set<String> dynamicMineralKeys = new HashSet<>();
    private FileConfiguration messagesConfig;
    private FileConfiguration pricesConfig;
    private FileConfiguration guiConfig;
    private FileConfiguration settingsGuiConfig;
    private DecimalFormat numberFormat = new DecimalFormat("#,###.##");

    public ConfigManager(iHopper plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        saveResourceIfMissing("messages.yml");
        saveResourceIfMissing("gui/storage.yml");
        saveResourceIfMissing("gui/sell.yml");
        saveResourceIfMissing("gui/settings.yml");
        saveResourceIfMissing("prices.yml");
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        removeLegacySellPrices();
        this.messagesConfig = loadYamlWithDefaults("messages.yml");
        FileConfiguration storageGuiConfig = loadYamlWithDefaults("gui/storage.yml");
        FileConfiguration sellGuiConfig = loadYamlWithDefaults("gui/sell.yml");
        FileConfiguration settingsGuiConfig = loadYamlWithDefaults("gui/settings.yml");
        this.pricesConfig = loadYamlWithDefaults("prices.yml");
        this.guiConfig = mergeYaml(storageGuiConfig, sellGuiConfig);
        this.settingsGuiConfig = settingsGuiConfig;
        loadNumberFormatter();
        loadMinerals();
    }

    public @NotNull FileConfiguration getMainConfig() {
        return plugin.getConfig();
    }

    public @NotNull FileConfiguration getGuiConfig() {
        return guiConfig;
    }

    public @NotNull FileConfiguration getSettingsGuiConfig() {
        return settingsGuiConfig;
    }

    public @NotNull Collection<MineralDefinition> getMinerals() {
        return Collections.unmodifiableCollection(minerals.values());
    }

    public int getDefaultMaterialCount() {
        int total = minerals.size();
        int dynamic = dynamicMineralKeys.size();
        return Math.max(0, total - dynamic);
    }

    public @Nullable MineralDefinition getMineral(String key) {
        if (key == null) {
            return null;
        }
        return minerals.get(key.toLowerCase(Locale.ROOT));
    }

    public @Nullable MineralDefinition getMineralByMaterial(@NotNull Material material) {
        return mineralsByMaterial.get(material);
    }

    public boolean isDynamicMineral(@NotNull String mineralKey) {
        return dynamicMineralKeys.contains(mineralKey.toLowerCase(Locale.ROOT));
    }

    public int getDefaultAddMaterialLimit() {
        int configured = plugin.getConfig().getInt("settings.add-material.default-limit", 12);
        return Math.max(configured, -1);
    }

    public int getAddMaterialUpgradeStep() {
        int configured = plugin.getConfig().getInt("settings.add-material.upgrade-step", 1);
        return Math.max(configured, 1);
    }

    public int getAddMaterialMaxLimit() {
        int configured = plugin.getConfig().getInt("settings.add-material.max-limit", -1);
        return Math.max(configured, -1);
    }

    public int getSpaceLimitUpgradeStep() {
        int configured = plugin.getConfig().getInt("settings.space-limit-upgrade.default-step", 1000);
        return Math.max(configured, 1);
    }

    public int getSpaceLimitUpgradeMaxLimit() {
        int configured = plugin.getConfig().getInt("settings.space-limit-upgrade.max-limit", -1);
        return Math.max(configured, -1);
    }

    public @NotNull MineralDefinition ensureMineralForMaterial(@NotNull Material material) {
        MineralDefinition existing = mineralsByMaterial.get(material);
        if (existing != null) {
            return existing;
        }

        if (plugin.getConfig().getConfigurationSection("minerals") == null) {
            plugin.getConfig().createSection("minerals");
        }

        String key = buildUniqueMaterialKey(material);
        String path = "minerals." + key + ".";
        long defaultMaxStorage = plugin.getConfig()
                .getLong("settings.dynamic-material.default-max-storage", -1L);
        if (defaultMaxStorage < 0L) {
            defaultMaxStorage = -1L;
        }

        plugin.getConfig().set(path + "material", material.name());
        plugin.getConfig().set(path + "display-name", "");
        plugin.getConfig().set(path + "max-storage", defaultMaxStorage);
        plugin.getConfig().set(path + "dynamic", true);
        plugin.saveConfig();

        double sellPrice = resolveSellPrice(key);
        MineralDefinition created = new MineralDefinition(key, material, "", sellPrice, defaultMaxStorage);
        minerals.put(key, created);
        dynamicMineralKeys.add(key);
        mineralsByMaterial.putIfAbsent(material, created);
        return created;
    }

    public boolean removeMineral(@NotNull String mineralKey) {
        String normalized = mineralKey.toLowerCase(Locale.ROOT);
        MineralDefinition removed = minerals.remove(normalized);
        if (removed == null) {
            return false;
        }

        dynamicMineralKeys.remove(normalized);
        plugin.getConfig().set("minerals." + normalized, null);
        plugin.saveConfig();
        if (pricesConfig != null) {
            pricesConfig.set("sell-prices." + normalized, null);
            savePricesConfig();
        }

        MineralDefinition currentByMaterial = mineralsByMaterial.get(removed.material());
        if (currentByMaterial != null && currentByMaterial.key().equals(normalized)) {
            MineralDefinition replacement = findFirstMineralByMaterial(removed.material());
            if (replacement == null) {
                mineralsByMaterial.remove(removed.material());
            } else {
                mineralsByMaterial.put(removed.material(), replacement);
            }
        }
        return true;
    }

    public String formatNumber(long value) {
        return numberFormat.format(value);
    }

    public String formatNumber(double value) {
        return numberFormat.format(value);
    }

    public @NotNull Component messageComponent(
            @NotNull String path,
            @NotNull Map<String, String> placeholders,
            @NotNull Map<String, Component> componentPlaceholders
    ) {
        String raw = messagesConfig.getString(path, "");
        if (raw.isEmpty()) {
            return Component.empty();
        }

        Map<String, String> merged = new HashMap<>();
        if (!placeholders.isEmpty()) {
            merged.putAll(placeholders);
        }
        merged.putIfAbsent("prefix", messagesConfig.getString("prefix", ""));

        return TextUtil.component(raw, merged, componentPlaceholders);
    }

    public void send(CommandSender sender, String path) {
        send(sender, path, Map.of());
    }

    public void send(@NotNull CommandSender sender, @NotNull String path, @NotNull Map<String, String> placeholders) {
        send(sender, path, placeholders, Map.of());
    }

    public void send(
            @NotNull CommandSender sender,
            @NotNull String path,
            @NotNull Map<String, String> placeholders,
            @NotNull Map<String, Component> componentPlaceholders
    ) {
        Component msg = messageComponent(path, placeholders, componentPlaceholders);
        if (!msg.equals(Component.empty())) {
            sender.sendMessage(msg);
        }
    }

    private void saveResourceIfMissing(String resource) {
        File target = new File(plugin.getDataFolder(), resource);
        if (!target.exists()) {
            plugin.saveResource(resource, false);
        }
    }

    private FileConfiguration loadYamlWithDefaults(String resourceName) {
        File file = new File(plugin.getDataFolder(), resourceName);
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);

        try (InputStream input = plugin.getResource(resourceName)) {
            if (input != null) {
                try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                    YamlConfiguration defaults = YamlConfiguration.loadConfiguration(reader);
                    config.setDefaults(defaults);
                }
            }
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not load defaults for " + resourceName + ": " + ex.getMessage());
        }

        return config;
    }

    private void loadNumberFormatter() {
        String pattern = plugin.getConfig().getString("settings.number-format", "#,###.##");
        try {
            this.numberFormat = new DecimalFormat(pattern);
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Invalid settings.number-format, fallback to #,###.##");
            this.numberFormat = new DecimalFormat("#,###.##");
        }
    }

    private void loadMinerals() {
        minerals.clear();
        mineralsByMaterial.clear();
        dynamicMineralKeys.clear();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("minerals");
        if (section == null) {
            plugin.getLogger().warning("No minerals section found in config.yml");
            return;
        }

        for (String key : section.getKeys(false)) {
            String basePath = key + ".";
            String materialName = section.getString(basePath + "material", "STONE");
            Material material = Material.matchMaterial(materialName.toUpperCase(Locale.ROOT));
            if (material == null) {
                plugin.getLogger().warning("Invalid material for mineral '" + key + "': " + materialName);
                continue;
            }

            String displayName = section.getString(basePath + "display-name");
            if (displayName == null) {
                displayName = "";
            } else {
                displayName = displayName.trim();
            }
            String normalized = key.toLowerCase(Locale.ROOT);
            double sellPrice = resolveSellPrice(normalized);
            long maxStorage = section.getLong(basePath + "max-storage", -1L);
            if (maxStorage < 0L) {
                maxStorage = -1L;
            }
            boolean dynamic = section.getBoolean(basePath + "dynamic", false);

            MineralDefinition mineral = new MineralDefinition(normalized, material, displayName, sellPrice, maxStorage);
            minerals.put(normalized, mineral);
            mineralsByMaterial.putIfAbsent(material, mineral);
            if (dynamic) {
                dynamicMineralKeys.add(normalized);
            }
        }
    }

    private @NotNull String buildUniqueMaterialKey(@NotNull Material material) {
        String base = material.name().toLowerCase(Locale.ROOT);
        String candidate = base;
        int suffix = 2;
        while (true) {
            MineralDefinition current = minerals.get(candidate);
            if (current == null) {
                return candidate;
            }
            if (current.material() == material) {
                return candidate;
            }
            candidate = base + "_" + suffix;
            suffix++;
        }
    }

    private @Nullable MineralDefinition findFirstMineralByMaterial(@NotNull Material material) {
        for (MineralDefinition mineral : minerals.values()) {
            if (mineral.material() == material) {
                return mineral;
            }
        }
        return null;
    }

    private double resolveSellPrice(@NotNull String mineralKey) {
        if (pricesConfig == null) {
            return 0.0D;
        }
        String path = "sell-prices." + mineralKey.toLowerCase(Locale.ROOT);
        return pricesConfig.getDouble(path, 0.0D);
    }

    private void savePricesConfig() {
        if (pricesConfig == null) {
            return;
        }

        File file = new File(plugin.getDataFolder(), "prices.yml");
        try {
            pricesConfig.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save prices.yml: " + ex.getMessage());
        }
    }

    private @NotNull FileConfiguration mergeYaml(@NotNull FileConfiguration primary, @NotNull FileConfiguration secondary) {
        YamlConfiguration merged = new YamlConfiguration();
        if (primary.getKeys(true).isEmpty() && secondary.getKeys(true).isEmpty()) {
            return merged;
        }

        for (String key : primary.getKeys(true)) {
            merged.set(key, primary.get(key));
        }
        for (String key : secondary.getKeys(true)) {
            merged.set(key, secondary.get(key));
        }
        return merged;
    }

    private void removeLegacySellPrices() {
        ConfigurationSection mineralsSection = plugin.getConfig().getConfigurationSection("minerals");
        if (mineralsSection == null) {
            return;
        }

        boolean changed = false;
        for (String key : mineralsSection.getKeys(false)) {
            String path = key + ".sell-price";
            if (!mineralsSection.contains(path)) {
                continue;
            }
            mineralsSection.set(path, null);
            changed = true;
        }

        if (changed) {
            plugin.saveConfig();
        }
    }
}
