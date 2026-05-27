package dev.letrongphuoc.ihopper;

import dev.letrongphuoc.ihopper.command.IHopperCommand;
import dev.letrongphuoc.ihopper.config.ConfigManager;
import dev.letrongphuoc.ihopper.data.StorageManager;
import dev.letrongphuoc.ihopper.gui.GuiManager;
import dev.letrongphuoc.ihopper.listener.InventoryListener;
import dev.letrongphuoc.ihopper.listener.MiningListener;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.scheduler.BukkitTask;

public final class iHopper extends JavaPlugin {

    private ConfigManager configManager;
    private StorageManager storageManager;
    private GuiManager guiManager;
    private Economy economy;
    private BukkitTask autoSaveTask;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.configManager.load();

        this.storageManager = new StorageManager(this, this.configManager);
        this.storageManager.load();

        this.guiManager = new GuiManager(this, this.configManager, this.storageManager);
        setupEconomy();

        IHopperCommand command = new IHopperCommand(this);
        PluginCommand ihopperCommand = getCommand("ihopper");
        PluginCommand khoCommand = getCommand("kho");
        if (ihopperCommand == null || khoCommand == null) {
            getLogger().severe("Commands /ihopper or /kho are missing in plugin.yml");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        ihopperCommand.setExecutor(command);
        ihopperCommand.setTabCompleter(command);
        khoCommand.setExecutor(command);
        khoCommand.setTabCompleter(command);

        getServer().getPluginManager().registerEvents(new InventoryListener(this), this);
        getServer().getPluginManager().registerEvents(new MiningListener(this), this);
        scheduleAutoSaveTask();
    }

    @Override
    public void onDisable() {
        cancelAutoSaveTask();
        if (this.storageManager != null) {
            this.storageManager.save();
        }
    }

    public void reloadPlugin() {
        this.configManager.reload();
        this.storageManager.reload();
        this.economy = null;
        setupEconomy();
        scheduleAutoSaveTask();
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public StorageManager getStorageManager() {
        return storageManager;
    }

    public GuiManager getGuiManager() {
        return guiManager;
    }

    public boolean depositToPlayer(Player player, double amount) {
        if (amount <= 0D) {
            return true;
        }
        if (economy == null) {
            return false;
        }
        EconomyResponse response = economy.depositPlayer(player, amount);
        return response.transactionSuccess();
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            getLogger().warning("Vault not found. Sell feature will be unavailable.");
            return;
        }

        RegisteredServiceProvider<Economy> registration =
                getServer().getServicesManager().getRegistration(Economy.class);
        if (registration == null) {
            getLogger().warning("No economy provider found. Sell feature will be unavailable.");
            return;
        }

        this.economy = registration.getProvider();
    }

    private void scheduleAutoSaveTask() {
        cancelAutoSaveTask();
        if (this.storageManager == null || this.configManager == null) {
            return;
        }

        int seconds = Math.max(0, this.configManager.getMainConfig().getInt("settings.save-interval-seconds", 30));
        if (seconds == 0) {
            return;
        }

        long period = seconds * 20L;
        this.autoSaveTask = getServer().getScheduler().runTaskTimerAsynchronously(
                this,
                () -> {
                    StorageManager manager = this.storageManager;
                    if (manager != null) {
                        manager.saveIfDirty();
                    }
                },
                period,
                period
        );
    }

    private void cancelAutoSaveTask() {
        if (this.autoSaveTask == null) {
            return;
        }
        this.autoSaveTask.cancel();
        this.autoSaveTask = null;
    }
}
