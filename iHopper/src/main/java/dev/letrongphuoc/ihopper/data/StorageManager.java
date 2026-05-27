package dev.letrongphuoc.ihopper.data;

import dev.letrongphuoc.ihopper.iHopper;
import dev.letrongphuoc.ihopper.config.ConfigManager;
import dev.letrongphuoc.ihopper.config.MineralDefinition;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.UUID;

public final class StorageManager {

    private final iHopper plugin;
    private final ConfigManager configManager;
    private File dataFile;
    private YamlConfiguration dataConfig = new YamlConfiguration();
    private boolean dirty;

    public StorageManager(iHopper plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    public synchronized void load() {
        loadFromDisk();
    }

    public synchronized void reload() {
        save();
        loadFromDisk();
    }

    public void save() {
        saveInternal(false);
    }

    public void saveIfDirty() {
        saveInternal(true);
    }

    private void saveInternal(boolean onlyIfDirty) {
        File targetFile;
        String snapshot;
        synchronized (this) {
            if (dataFile == null) {
                return;
            }
            if (onlyIfDirty && !dirty) {
                return;
            }
            targetFile = dataFile;
            snapshot = dataConfig.saveToString();
            dirty = false;
        }

        try {
            Files.writeString(targetFile.toPath(), snapshot, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            synchronized (this) {
                dirty = true;
            }
            plugin.getLogger().warning("Could not save storage file: " + ex.getMessage());
        }
    }

    public synchronized long getStored(@NotNull UUID playerId, @NotNull String mineralKey) {
        return dataConfig.getLong(path(playerId, mineralKey), 0L);
    }

    public synchronized boolean isAutoPickupEnabled(@NotNull UUID playerId) {
        return getPlayerSetting(playerId, "auto-pickup", defaultAutoPickupEnabled());
    }

    public synchronized boolean isMineToStorageEnabled(@NotNull UUID playerId) {
        return getPlayerSetting(playerId, "mine-to-storage", defaultMineToStorageEnabled());
    }

    public synchronized boolean isMineNotifyEnabled(@NotNull UUID playerId) {
        return getPlayerSetting(playerId, "mine-notify", defaultMineNotifyEnabled());
    }

    public synchronized boolean toggleAutoPickup(@NotNull UUID playerId) {
        boolean enabled = !isAutoPickupEnabled(playerId);
        setPlayerSetting(playerId, "auto-pickup", enabled, defaultAutoPickupEnabled());
        return enabled;
    }

    public synchronized boolean toggleMineToStorage(@NotNull UUID playerId) {
        boolean enabled = !isMineToStorageEnabled(playerId);
        setPlayerSetting(playerId, "mine-to-storage", enabled, defaultMineToStorageEnabled());
        return enabled;
    }

    public synchronized boolean toggleMineNotify(@NotNull UUID playerId) {
        boolean enabled = !isMineNotifyEnabled(playerId);
        setPlayerSetting(playerId, "mine-notify", enabled, defaultMineNotifyEnabled());
        return enabled;
    }

    public synchronized int getAddMaterialLimit(@NotNull UUID playerId) {
        int configuredDefault = configManager.getDefaultAddMaterialLimit();
        String path = addMaterialLimitPath(playerId);
        if (!dataConfig.contains(path)) {
            return configuredDefault;
        }
        return Math.max(dataConfig.getInt(path, configuredDefault), -1);
    }

    public synchronized int getUnlockedDynamicMaterialCount(@NotNull UUID playerId) {
        ConfigurationSection section = dataConfig.getConfigurationSection(addMaterialUnlockedPath(playerId));
        if (section == null) {
            return 0;
        }

        int count = 0;
        for (String key : section.getKeys(false)) {
            if (section.getBoolean(key, false)) {
                count++;
            }
        }
        return count;
    }

    public synchronized boolean needsDynamicMaterialUnlock(@NotNull UUID playerId, @NotNull String mineralKey) {
        String normalized = mineralKey.toLowerCase(Locale.ROOT);
        return !dataConfig.getBoolean(addMaterialUnlockedPath(playerId) + "." + normalized, false);
    }

    public synchronized void unlockDynamicMaterial(@NotNull UUID playerId, @NotNull String mineralKey) {
        rememberPlayerName(playerId);
        String normalized = mineralKey.toLowerCase(Locale.ROOT);
        String path = addMaterialUnlockedPath(playerId) + "." + normalized;
        if (dataConfig.getBoolean(path, false)) {
            return;
        }
        dataConfig.set(path, true);
        markDirty();
    }

    public synchronized int upgradeAddMaterialLimit(@NotNull UUID playerId, int amount) {
        rememberPlayerName(playerId);
        int current = getAddMaterialLimit(playerId);
        if (current < 0) {
            return -1;
        }

        int safeAmount = Math.max(0, amount);
        if (safeAmount == 0) {
            return current;
        }

        long summed = (long) current + safeAmount;
        int updated = summed > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) summed;

        int configuredMax = configManager.getAddMaterialMaxLimit();
        if (configuredMax >= 0) {
            updated = Math.min(updated, configuredMax);
        }

        dataConfig.set(addMaterialLimitPath(playerId), updated);
        markDirty();
        return updated;
    }

    public synchronized void setStored(@NotNull UUID playerId, @NotNull String mineralKey, long amount) {
        rememberPlayerName(playerId);
        String path = path(playerId, mineralKey);
        long safeAmount = Math.max(0L, amount);
        if (safeAmount == 0L) {
            dataConfig.set(path, null);
        } else {
            dataConfig.set(path, safeAmount);
        }
        markDirty();
    }

    public synchronized long addStoredAmount(@NotNull UUID playerId, @NotNull String mineralKey, long amount) {
        if (amount <= 0L) {
            return 0L;
        }

        long maxStorage = getMaterialStorageLimit(playerId, mineralKey);
        long current = getStored(playerId, mineralKey);
        long accepted = amount;
        if (maxStorage >= 0L) {
            long remaining = Math.max(0L, maxStorage - current);
            accepted = Math.min(amount, remaining);
        }
        if (accepted == 0L) {
            return 0L;
        }

        long updated = current + accepted;
        setStored(playerId, mineralKey, updated);
        return accepted;
    }

    public synchronized long removeStored(@NotNull UUID playerId, @NotNull String mineralKey, long amount) {
        if (amount <= 0L) {
            return 0L;
        }

        long current = getStored(playerId, mineralKey);
        long removed = Math.min(current, amount);
        setStored(playerId, mineralKey, current - removed);
        return removed;
    }

    public synchronized long getRemainingCapacity(@NotNull UUID playerId, @NotNull String mineralKey) {
        long maxStorage = getMaterialStorageLimit(playerId, mineralKey);
        if (maxStorage < 0L) {
            return Long.MAX_VALUE;
        }

        long current = getStored(playerId, mineralKey);
        return Math.max(0L, maxStorage - current);
    }

    public synchronized long getMaterialStorageLimit(@NotNull UUID playerId, @NotNull String mineralKey) {
        long baseLimit = getMaxStorage(mineralKey);
        if (baseLimit < 0L) {
            return -1L;
        }

        String normalizedKey = normalizeMineralKey(mineralKey);
        String path = materialSpaceLimitPath(playerId, normalizedKey);
        if (!dataConfig.contains(path)) {
            return baseLimit;
        }

        long overrideLimit = dataConfig.getLong(path, baseLimit);
        if (overrideLimit < 0L) {
            return -1L;
        }
        return Math.max(baseLimit, overrideLimit);
    }

    public synchronized long getTotalStored(@NotNull String mineralKey) {
        String normalizedKey = normalizeMineralKey(mineralKey);
        ConfigurationSection players = dataConfig.getConfigurationSection("players");
        if (players == null) {
            return 0L;
        }

        long total = 0L;
        for (String playerKey : players.getKeys(false)) {
            long value = Math.max(0L, dataConfig.getLong(path(playerKey, normalizedKey), 0L));
            if (Long.MAX_VALUE - total < value) {
                return Long.MAX_VALUE;
            }
            total += value;
        }
        return total;
    }

    public synchronized void clearMaterialData(@NotNull String mineralKey) {
        String normalizedKey = normalizeMineralKey(mineralKey);

        ConfigurationSection players = dataConfig.getConfigurationSection("players");
        if (players != null) {
            for (String playerKey : players.getKeys(false)) {
                dataConfig.set(path(playerKey, normalizedKey), null);
            }
        }

        ConfigurationSection upgrades = dataConfig.getConfigurationSection("material-upgrades");
        if (upgrades != null) {
            for (String playerKey : upgrades.getKeys(false)) {
                dataConfig.set(addMaterialUnlockedPath(playerKey) + "." + normalizedKey, null);
                dataConfig.set(materialSpaceLimitPath(playerKey, normalizedKey), null);
            }
        }

        markDirty();
    }

    public synchronized long upgradeMaterialStorageLimit(
            @NotNull UUID playerId,
            @NotNull String mineralKey,
            long amount
    ) {
        rememberPlayerName(playerId);
        long current = getMaterialStorageLimit(playerId, mineralKey);
        if (current < 0L) {
            return -1L;
        }

        long safeAmount = Math.max(0L, amount);
        if (safeAmount == 0L) {
            return current;
        }

        long updated;
        if (Long.MAX_VALUE - current < safeAmount) {
            updated = Long.MAX_VALUE;
        } else {
            updated = current + safeAmount;
        }

        int configuredMax = configManager.getSpaceLimitUpgradeMaxLimit();
        if (configuredMax >= 0) {
            updated = Math.min(updated, configuredMax);
        }

        String normalizedKey = normalizeMineralKey(mineralKey);
        dataConfig.set(materialSpaceLimitPath(playerId, normalizedKey), updated);
        markDirty();
        return updated;
    }

    public synchronized long getMaxStorage(@NotNull String mineralKey) {
        MineralDefinition mineral = configManager.getMineral(mineralKey);
        if (mineral == null) {
            return -1L;
        }
        return mineral.maxStorage();
    }

    private void loadFromDisk() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().warning("Could not create plugin data folder.");
        }

        String fileName = configManager.getMainConfig().getString("settings.data-file");
        if (fileName == null || fileName.isBlank()) {
            fileName = "playerdata.yml";
        }
        fileName = fileName.toLowerCase(Locale.ROOT).endsWith(".yml") ? fileName : fileName + ".yml";

        this.dataFile = new File(plugin.getDataFolder(), fileName);
        if (!dataFile.exists()) {
            try {
                if (dataFile.getParentFile() != null && !dataFile.getParentFile().exists()) {
                    if (!dataFile.getParentFile().mkdirs()) {
                        plugin.getLogger().warning("Could not create folder for storage file: " + dataFile.getParent());
                    }
                }
                if (!dataFile.createNewFile()) {
                    plugin.getLogger().warning("Could not create storage file: " + dataFile.getName());
                }
            } catch (IOException ex) {
                plugin.getLogger().warning("Could not create storage file: " + ex.getMessage());
            }
        }

        this.dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        dirty = false;
        populateKnownPlayerNames();
    }

    private String path(@NotNull UUID playerId, @NotNull String mineralKey) {
        return "players." + playerId + "." + mineralKey;
    }

    private String path(@NotNull String playerId, @NotNull String mineralKey) {
        return "players." + playerId + "." + mineralKey;
    }

    private String addMaterialLimitPath(@NotNull UUID playerId) {
        return "material-upgrades." + playerId + ".limit";
    }

    private String addMaterialUnlockedPath(@NotNull UUID playerId) {
        return "material-upgrades." + playerId + ".unlocked";
    }

    private String addMaterialUnlockedPath(@NotNull String playerId) {
        return "material-upgrades." + playerId + ".unlocked";
    }

    private String materialSpaceLimitPath(@NotNull UUID playerId, @NotNull String mineralKey) {
        return "material-upgrades." + playerId + ".space-limits." + mineralKey;
    }

    private String materialSpaceLimitPath(@NotNull String playerId, @NotNull String mineralKey) {
        return "material-upgrades." + playerId + ".space-limits." + mineralKey;
    }

    private String playerSettingPath(@NotNull UUID playerId, @NotNull String key) {
        return "player-settings." + playerId + "." + key;
    }

    private String playerNamePath(@NotNull UUID playerId) {
        return "player-names." + playerId;
    }

    private boolean getPlayerSetting(@NotNull UUID playerId, @NotNull String key, boolean defaultValue) {
        return dataConfig.getBoolean(playerSettingPath(playerId, key), defaultValue);
    }

    private void setPlayerSetting(@NotNull UUID playerId, @NotNull String key, boolean value, boolean defaultValue) {
        rememberPlayerName(playerId);
        String path = playerSettingPath(playerId, key);
        if (value == defaultValue) {
            dataConfig.set(path, null);
        } else {
            dataConfig.set(path, value);
        }
        markDirty();
    }

    private void rememberPlayerName(@NotNull UUID playerId) {
        if (rememberPlayerNameInternal(playerId)) {
            markDirty();
        }
    }

    private boolean rememberPlayerNameInternal(@NotNull UUID playerId) {
        String current = dataConfig.getString(playerNamePath(playerId), "");
        Player online = Bukkit.getPlayer(playerId);
        String resolved = online != null ? online.getName() : current;

        if (resolved.isBlank()) {
            String offlineName = Bukkit.getOfflinePlayer(playerId).getName();
            if (offlineName == null || offlineName.isBlank()) {
                return false;
            }
            resolved = offlineName;
        }

        if (resolved.equals(current)) {
            return false;
        }

        dataConfig.set(playerNamePath(playerId), resolved);
        return true;
    }

    private void populateKnownPlayerNames() {
        boolean changed = false;
        changed |= populateKnownPlayerNamesFromSection(dataConfig.getConfigurationSection("players"));
        changed |= populateKnownPlayerNamesFromSection(dataConfig.getConfigurationSection("material-upgrades"));
        changed |= populateKnownPlayerNamesFromSection(dataConfig.getConfigurationSection("player-settings"));

        if (changed) {
            save();
        }
    }

    private void markDirty() {
        dirty = true;
    }

    private boolean populateKnownPlayerNamesFromSection(ConfigurationSection section) {
        if (section == null) {
            return false;
        }

        boolean changed = false;
        for (String key : section.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                if (rememberPlayerNameInternal(uuid)) {
                    changed = true;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return changed;
    }

    private boolean defaultAutoPickupEnabled() {
        return configManager.getMainConfig().getBoolean("settings.player-settings-defaults.auto-pickup", true);
    }

    private boolean defaultMineToStorageEnabled() {
        return configManager.getMainConfig().getBoolean("settings.player-settings-defaults.mine-to-storage", true);
    }

    private boolean defaultMineNotifyEnabled() {
        return configManager.getMainConfig().getBoolean("settings.player-settings-defaults.mine-notify", true);
    }

    private @NotNull String normalizeMineralKey(@NotNull String mineralKey) {
        return mineralKey.toLowerCase(Locale.ROOT);
    }
}
