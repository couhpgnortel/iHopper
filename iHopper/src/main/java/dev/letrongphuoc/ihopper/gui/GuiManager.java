package dev.letrongphuoc.ihopper.gui;

import dev.letrongphuoc.ihopper.iHopper;
import dev.letrongphuoc.ihopper.config.ConfigManager;
import dev.letrongphuoc.ihopper.config.MineralDefinition;
import dev.letrongphuoc.ihopper.data.StorageManager;
import dev.letrongphuoc.ihopper.gui.menu.AddMaterialMenuHolder;
import dev.letrongphuoc.ihopper.gui.menu.ActionMenuHolder;
import dev.letrongphuoc.ihopper.gui.menu.MainMenuHolder;
import dev.letrongphuoc.ihopper.gui.menu.HopperSettingsMenuHolder;
import dev.letrongphuoc.ihopper.util.MineralNameUtil;
import dev.letrongphuoc.ihopper.util.SlotParser;
import dev.letrongphuoc.ihopper.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class GuiManager {

    private final iHopper plugin;
    private final ConfigManager configManager;
    private final StorageManager storageManager;
    private final Map<UUID, SortState> sortStates = new HashMap<>();

    public GuiManager(iHopper plugin, ConfigManager configManager, StorageManager storageManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.storageManager = storageManager;
    }

    public void openMain(@NotNull Player player) {
        openMain(player, 0);
    }

    public void openMain(@NotNull Player player, int requestedPage) {
        FileConfiguration gui = configManager.getGuiConfig();
        int size = normalizeSize(gui.getInt("main.size", 54));
        List<Integer> mineralSlots = new ArrayList<>(SlotParser.parseSlots(gui.get("main.mineral-slots"), size));
        if (mineralSlots.isEmpty()) {
            for (int slot = 0; slot < size; slot++) {
                mineralSlots.add(slot);
            }
        }

        List<MineralDefinition> minerals = new ArrayList<>(configManager.getMinerals());
        SortState sortState = resolveSortState(player.getUniqueId());
        Map<String, Long> storedCache = new HashMap<>();
        sortMinerals(player.getUniqueId(), minerals, sortState, storedCache);

        int perPage = Math.max(1, mineralSlots.size());
        int totalPages = Math.max(1, (minerals.size() + perPage - 1) / perPage);
        int page = Math.max(0, Math.min(requestedPage, totalPages - 1));

        Map<String, String> mainPlaceholders = mainMenuPlaceholders(player, minerals.size(), page, totalPages);
        addMaterialLimitPlaceholders(player, mainPlaceholders);
        addHopperSettingPlaceholders(player, mainPlaceholders);
        addSortPlaceholders(mainPlaceholders, sortState);
        Component title = TextUtil.component(gui.getString("main.title", "&8iHopper"), mainPlaceholders, Map.of());

        MainMenuHolder holder = new MainMenuHolder();
        holder.setPage(page);

        Inventory inventory = Bukkit.createInventory(holder, size, title);
        holder.setInventory(inventory);

        applyDecorations(inventory, "main.decorations");

        int startIndex = page * perPage;
        for (int i = 0; i < perPage && startIndex + i < minerals.size(); i++) {
            MineralDefinition mineral = minerals.get(startIndex + i);
            int slot = mineralSlots.get(i);
            long stored = storedCache.computeIfAbsent(
                    mineral.key(),
                    key -> storageManager.getStored(player.getUniqueId(), key)
            );
            ItemStack item = buildMainMineralItem(player, mineral, stored);
            inventory.setItem(slot, item);
            holder.bindMineral(slot, mineral.key());
        }
        applyMineralSlotDecorations(inventory, mineralSlots);

        setMainSpecialButtons(player, holder, inventory, page, totalPages, minerals.size(), sortState);
        setMainPlayerHead(player, inventory, page, totalPages, minerals.size(), sortState);

        player.openInventory(inventory);
    }

    public void openAddMaterial(@NotNull Player player, int returnPage) {
        FileConfiguration gui = configManager.getGuiConfig();
        String titleTemplate = gui.getString("main.add-material-menu.title", "&8Them vat lieu");
        Map<String, String> placeholders = mainMenuPlaceholders(player, 0, returnPage, 1);
        addMaterialLimitPlaceholders(player, placeholders);
        Component title = TextUtil.component(titleTemplate, placeholders, Map.of());

        AddMaterialMenuHolder holder = new AddMaterialMenuHolder(returnPage);
        Inventory inventory = Bukkit.createInventory(holder, InventoryType.DISPENSER, title);
        holder.setInventory(inventory);
        holder.setBlockedSlots(resolveAddMaterialBlockedSlots(inventory.getSize()));
        applyDecorations(inventory, "main.add-material-menu.decorations");

        player.openInventory(inventory);
    }

    public void openSettings(@NotNull Player player, int returnPage) {
        FileConfiguration settingsGui = configManager.getSettingsGuiConfig();
        int size = normalizeSize(settingsGui.getInt("settings-menu.size", 27));
        String titleTemplate = settingsGui.getString("settings-menu.title", "&8Cai Dat Kho");
        Map<String, String> placeholders = mainMenuPlaceholders(player, 0, returnPage, 1);
        addMaterialLimitPlaceholders(player, placeholders);
        addHopperSettingPlaceholders(player, placeholders);
        Component title = TextUtil.component(titleTemplate, placeholders, Map.of());

        HopperSettingsMenuHolder holder = new HopperSettingsMenuHolder(returnPage);
        Inventory inventory = Bukkit.createInventory(holder, size, title);
        holder.setInventory(inventory);
        applyDecorations(inventory, settingsGui, "settings-menu.decorations");

        setSettingsButton(
                inventory,
                holder,
                settingsGui,
                "settings-menu.auto-pickup-button",
                HopperSettingsMenuHolder.SettingsActionType.TOGGLE_AUTO_PICKUP,
                placeholders
        );
        setSettingsButton(
                inventory,
                holder,
                settingsGui,
                "settings-menu.mine-to-storage-button",
                HopperSettingsMenuHolder.SettingsActionType.TOGGLE_MINE_TO_STORAGE,
                placeholders
        );
        setSettingsButton(
                inventory,
                holder,
                settingsGui,
                "settings-menu.notify-button",
                HopperSettingsMenuHolder.SettingsActionType.TOGGLE_NOTIFY,
                placeholders
        );
        setSettingsButton(
                inventory,
                holder,
                settingsGui,
                "settings-menu.back-button",
                HopperSettingsMenuHolder.SettingsActionType.BACK_TO_MAIN,
                placeholders
        );

        player.openInventory(inventory);
    }

    public boolean isAddMaterialBlacklisted(@NotNull Material material) {
        return isMaterialBlacklisted(material, resolveAddMaterialBlacklistRules());
    }

    public boolean shouldBlockAddMaterialToMenu(
            @NotNull Player player,
            @NotNull Inventory addMaterialInventory,
            @Nullable ItemStack stack,
            boolean notify
    ) {
        if (stack == null || stack.getType() == Material.AIR || stack.getAmount() <= 0) {
            return false;
        }
        if (!isVanillaStorageItem(stack)) {
            if (notify) {
                configManager.send(player, "errors.add-material-only-vanilla");
            }
            return true;
        }
        return shouldBlockAddMaterialToMenu(player, addMaterialInventory, stack.getType(), notify);
    }

    public boolean shouldBlockAddMaterialToMenu(
            @NotNull Player player,
            @NotNull Inventory addMaterialInventory,
            @NotNull Material material,
            boolean notify
    ) {
        if (material == Material.AIR) {
            return false;
        }

        if (isAddMaterialBlacklisted(material)) {
            if (notify) {
                configManager.send(player, "errors.add-material-blacklisted");
            }
            return true;
        }

        java.util.UUID playerId = player.getUniqueId();
        if (!requiresDynamicMaterialSlot(playerId, material)) {
            return false;
        }

        long totalLimit = resolveTotalMaterialLimit(storageManager.getAddMaterialLimit(playerId));
        if (totalLimit < 0L) {
            return false;
        }

        long totalUsed = resolveTotalMaterialUsed(storageManager.getUnlockedDynamicMaterialCount(playerId));
        Set<Material> pending = collectPendingDynamicMaterials(playerId, addMaterialInventory);
        if (pending.contains(material)) {
            return false;
        }

        long consumed = totalUsed + pending.size();
        if (consumed >= totalLimit) {
            if (notify) {
                notifyAddMaterialLimitReached(player, totalLimit, consumed);
            }
            return true;
        }
        return false;
    }

    public void openAction(@NotNull Player player, @NotNull String mineralKey, int returnPage) {
        MineralDefinition mineral = configManager.getMineral(mineralKey);
        if (mineral == null) {
            configManager.send(player, "errors.mineral-not-found");
            return;
        }

        long stored = storageManager.getStored(player.getUniqueId(), mineral.key());
        FileConfiguration gui = configManager.getGuiConfig();

        int size = normalizeSize(gui.getInt("action.size", 54));
        String titleTemplate = gui.getString("action.title", "&8{mineral}");
        Map<String, String> titlePlaceholders = placeholders(player, mineral, stored, 0L, 0.0D);
        Component title = TextUtil.component(
                titleTemplate,
                titlePlaceholders,
                mineralComponentPlaceholders(mineral)
        );

        ActionMenuHolder holder = new ActionMenuHolder(mineral.key(), returnPage);
        Inventory inventory = Bukkit.createInventory(holder, size, title);
        holder.setInventory(inventory);

        applyDecorations(inventory, "action.decorations");
        setInfoItem(player, inventory, mineral, stored);
        setAmountButtons(player, inventory, holder, mineral, stored, "action.withdraw", ActionMenuHolder.ActionType.WITHDRAW);
        setAmountButtons(player, inventory, holder, mineral, stored, resolveSellButtonsPath(gui), ActionMenuHolder.ActionType.SELL);
        setSingleButton(player, inventory, holder, mineral, stored, "action.sell-all", ActionMenuHolder.ActionType.SELL_ALL);
        setSingleButton(player, inventory, holder, mineral, stored, "action.back", ActionMenuHolder.ActionType.BACK);

        player.openInventory(inventory);
    }

    public void handleMainClick(
            @NotNull Player player,
            @NotNull MainMenuHolder holder,
            int rawSlot,
            @NotNull ClickType clickType
    ) {
        String mineralKey = holder.getMineralKey(rawSlot);
        if (mineralKey == null) {
            MainMenuHolder.MainActionType actionType = holder.getAction(rawSlot);
            if (actionType == null) {
                return;
            }

            switch (actionType) {
                case OPEN_SETTINGS -> Bukkit.getScheduler().runTask(plugin, () -> openSettings(player, holder.getPage()));
                case OPEN_ADD_MATERIAL -> Bukkit.getScheduler().runTask(plugin, () -> openAddMaterial(player, holder.getPage()));
                case DEPOSIT_ALL_FROM_INVENTORY -> Bukkit.getScheduler().runTask(plugin, () -> {
                    depositAllFromInventory(player);
                    openMain(player, holder.getPage());
                });
                case SORT -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (clickType.isRightClick()) {
                        toggleSortDirection(player.getUniqueId());
                    } else {
                        cycleSortMode(player.getUniqueId());
                    }
                    openMain(player, holder.getPage());
                });
                case CLOSE_MENU -> Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
                case PREVIOUS_PAGE -> Bukkit.getScheduler().runTask(plugin, () -> openMain(player, holder.getPage() - 1));
                case NEXT_PAGE -> Bukkit.getScheduler().runTask(plugin, () -> openMain(player, holder.getPage() + 1));
            }
            return;
        }

        if (clickType == ClickType.SHIFT_LEFT) {
            Bukkit.getScheduler().runTask(plugin, () -> tryRemoveMaterial(player, mineralKey, holder.getPage()));
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> openAction(player, mineralKey, holder.getPage()));
    }

    public void handleSettingsClick(
            @NotNull Player player,
            @NotNull HopperSettingsMenuHolder holder,
            int rawSlot
    ) {
        HopperSettingsMenuHolder.SettingsActionType actionType = holder.getAction(rawSlot);
        if (actionType == null) {
            return;
        }

        switch (actionType) {
            case TOGGLE_AUTO_PICKUP -> {
                boolean enabled = storageManager.toggleAutoPickup(player.getUniqueId());
                configManager.send(player, "events.setting-auto-pickup-updated", Map.of(
                        "status", plainStatusText(enabled),
                        "status_colored", coloredStatusText(enabled),
                        "value_raw", String.valueOf(enabled)
                ));
                Bukkit.getScheduler().runTask(plugin, () -> openSettings(player, holder.getReturnPage()));
            }
            case TOGGLE_MINE_TO_STORAGE -> {
                boolean enabled = storageManager.toggleMineToStorage(player.getUniqueId());
                configManager.send(player, "events.setting-mine-to-storage-updated", Map.of(
                        "status", plainStatusText(enabled),
                        "status_colored", coloredStatusText(enabled),
                        "value_raw", String.valueOf(enabled)
                ));
                Bukkit.getScheduler().runTask(plugin, () -> openSettings(player, holder.getReturnPage()));
            }
            case TOGGLE_NOTIFY -> {
                boolean enabled = storageManager.toggleMineNotify(player.getUniqueId());
                configManager.send(player, "events.setting-notify-updated", Map.of(
                        "status", plainStatusText(enabled),
                        "status_colored", coloredStatusText(enabled),
                        "value_raw", String.valueOf(enabled)
                ));
                Bukkit.getScheduler().runTask(plugin, () -> openSettings(player, holder.getReturnPage()));
            }
            case BACK_TO_MAIN -> Bukkit.getScheduler().runTask(plugin, () -> openMain(player, holder.getReturnPage()));
        }
    }

    public void handleActionClick(@NotNull Player player, @NotNull ActionMenuHolder holder, int rawSlot) {
        ActionMenuHolder.ActionButton action = holder.getAction(rawSlot);
        if (action == null) {
            return;
        }

        MineralDefinition mineral = configManager.getMineral(holder.getMineralKey());
        if (mineral == null) {
            configManager.send(player, "errors.mineral-not-found");
            return;
        }

        switch (action.type()) {
            case BACK -> Bukkit.getScheduler().runTask(plugin, () -> openMain(player, holder.getReturnPage()));
            case WITHDRAW -> {
                withdraw(player, mineral, action.amountKey());
                refreshAction(player, mineral.key(), holder.getReturnPage());
            }
            case SELL -> {
                sellByAmount(player, mineral, action.amountKey());
                refreshAction(player, mineral.key(), holder.getReturnPage());
            }
            case SELL_ALL -> {
                sellByAmount(player, mineral, "ALL");
                refreshAction(player, mineral.key(), holder.getReturnPage());
            }
        }
    }

    public void handleAddMaterialClose(
            @NotNull Player player,
            @NotNull AddMaterialMenuHolder holder,
            @NotNull Inventory inventory
    ) {
        if (!player.isOnline()) {
            return;
        }

        java.util.UUID playerId = player.getUniqueId();
        long totalAdded = 0L;
        int dynamicMaterialLimit = storageManager.getAddMaterialLimit(playerId);
        int unlockedDynamicMaterials = storageManager.getUnlockedDynamicMaterialCount(playerId);
        AddMaterialCloseState closeState = new AddMaterialCloseState();
        List<String> blacklistRules = resolveAddMaterialBlacklistRules();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (holder.isBlockedSlot(slot)) {
                continue;
            }

            ItemStack stack = inventory.getItem(slot);
            if (stack == null || stack.getType() == Material.AIR || stack.getAmount() <= 0) {
                continue;
            }

            if (!isVanillaStorageItem(stack)) {
                closeState.totalReturned += returnItemToPlayer(player, stack.clone());
                if (!closeState.notifiedNonVanilla) {
                    configManager.send(player, "errors.add-material-only-vanilla");
                    closeState.notifiedNonVanilla = true;
                }
                continue;
            }

            if (isMaterialBlacklisted(stack.getType(), blacklistRules)) {
                closeState.totalReturned += returnItemToPlayer(player, stack.clone());
                continue;
            }

            MineralDefinition mineral = configManager.getMineralByMaterial(stack.getType());
            boolean createdNow = false;
            if (mineral == null) {
                if (rejectWhenNoDynamicMaterialSlot(player, stack, dynamicMaterialLimit, unlockedDynamicMaterials, closeState)) {
                    continue;
                }
                mineral = configManager.ensureMineralForMaterial(stack.getType());
                createdNow = true;
            }

            boolean isDynamic = createdNow || configManager.isDynamicMineral(mineral.key());
            if (isDynamic && storageManager.needsDynamicMaterialUnlock(playerId, mineral.key())) {
                if (rejectWhenNoDynamicMaterialSlot(player, stack, dynamicMaterialLimit, unlockedDynamicMaterials, closeState)) {
                    continue;
                }

                storageManager.unlockDynamicMaterial(playerId, mineral.key());
                unlockedDynamicMaterials++;
            }

            long accepted = storageManager.addStoredAmount(playerId, mineral.key(), stack.getAmount());
            totalAdded += accepted;

            long leftover = stack.getAmount() - accepted;
            if (leftover > 0L) {
                ItemStack overflow = stack.clone();
                overflow.setAmount((int) Math.min(Integer.MAX_VALUE, leftover));
                closeState.totalReturned += returnItemToPlayer(player, overflow);
            }
        }

        inventory.clear();

        if (totalAdded > 0L) {
            configManager.send(player, "events.quick-add-success", Map.of(
                    "amount", configManager.formatNumber(totalAdded),
                    "amount_raw", String.valueOf(totalAdded)
            ));
        }
        if (closeState.totalReturned > 0L) {
            configManager.send(player, "events.quick-add-returned", Map.of(
                    "amount", configManager.formatNumber(closeState.totalReturned),
                    "amount_raw", String.valueOf(closeState.totalReturned)
            ));
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!plugin.isEnabled() || !player.isOnline()) {
                return;
            }

            Inventory topInventory = player.getOpenInventory().getTopInventory();
            if (topInventory.getType() != InventoryType.CRAFTING) {
                return;
            }

            openMain(player, holder.getReturnPage());
        });
    }

    private void refreshAction(@NotNull Player player, @NotNull String mineralKey, int returnPage) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                openAction(player, mineralKey, returnPage);
            }
        });
    }

    private void tryRemoveMaterial(@NotNull Player player, @NotNull String mineralKey, int returnPage) {
        MineralDefinition mineral = configManager.getMineral(mineralKey);
        if (mineral == null) {
            configManager.send(player, "errors.mineral-not-found");
            openMain(player, returnPage);
            return;
        }

        long totalStored = storageManager.getTotalStored(mineral.key());
        if (totalStored > 0L) {
            sendMineralMessage(player, mineral, "errors.material-remove-not-empty", totalStored, totalStored, 0.0D);
            return;
        }

        boolean removed = configManager.removeMineral(mineral.key());
        if (!removed) {
            configManager.send(player, "errors.mineral-not-found");
            return;
        }

        storageManager.clearMaterialData(mineral.key());
        sendMineralMessage(player, mineral, "events.material-remove-success", 0L, 0L, 0.0D);
        openMain(player, returnPage);
    }

    private void depositAllFromInventory(@NotNull Player player) {
        long totalAccepted = 0L;
        long affectedMinerals = 0L;

        for (MineralDefinition mineral : configManager.getMinerals()) {
            long available = countMaterial(player, mineral.material());
            if (available <= 0L) {
                continue;
            }

            long remainingCapacity = storageManager.getRemainingCapacity(player.getUniqueId(), mineral.key());
            if (remainingCapacity <= 0L) {
                continue;
            }

            long toStore = Math.min(available, remainingCapacity);
            long removed = removeMaterial(player, mineral.material(), toStore);
            if (removed <= 0L) {
                continue;
            }

            long accepted = storageManager.addStoredAmount(player.getUniqueId(), mineral.key(), removed);
            if (accepted < removed) {
                addMaterial(player, mineral.material(), removed - accepted);
            }
            if (accepted > 0L) {
                totalAccepted += accepted;
                affectedMinerals++;
            }
        }

        if (totalAccepted <= 0L) {
            configManager.send(player, "events.deposit-all-empty");
            return;
        }

        configManager.send(player, "events.deposit-all-success", Map.of(
                "amount", configManager.formatNumber(totalAccepted),
                "amount_raw", String.valueOf(totalAccepted),
                "minerals", String.valueOf(affectedMinerals),
                "minerals_raw", String.valueOf(affectedMinerals)
        ));
    }

    private void withdraw(@NotNull Player player, @NotNull MineralDefinition mineral, @NotNull String amountKey) {
        StorageRequest request = resolveStorageRequest(player, mineral, amountKey);
        if (request == null) {
            return;
        }
        long stored = request.stored();
        long requested = request.requested();

        long capacity = availableCapacity(player, mineral.material());
        if (capacity <= 0L) {
            sendMineralMessage(player, mineral, "errors.inventory-full", stored, 0L, 0.0D);
            return;
        }

        long toGive = Math.min(requested, capacity);
        long added = addMaterial(player, mineral.material(), toGive);
        if (added <= 0L) {
            sendMineralMessage(player, mineral, "errors.inventory-full", stored, 0L, 0.0D);
            return;
        }

        long removed = storageManager.removeStored(player.getUniqueId(), mineral.key(), added);
        long newStored = stored - removed;
        if (removed < requested) {
            sendMineralMessage(player, mineral, "events.withdraw-partial", newStored, removed, 0.0D);
        } else {
            sendMineralMessage(player, mineral, "events.withdraw-success", newStored, removed, 0.0D);
        }
    }

    private void sellByAmount(@NotNull Player player, @NotNull MineralDefinition mineral, @NotNull String amountKey) {
        StorageRequest request = resolveStorageRequest(player, mineral, amountKey);
        if (request == null) {
            return;
        }
        long stored = request.stored();
        long requested = request.requested();

        long removed = storageManager.removeStored(player.getUniqueId(), mineral.key(), requested);
        if (removed <= 0L) {
            sendMineralMessage(player, mineral, "errors.empty-storage", stored, 0L, 0.0D);
            return;
        }

        double money = removed * mineral.sellPrice();
        if (!plugin.depositToPlayer(player, money)) {
            storageManager.addStoredAmount(player.getUniqueId(), mineral.key(), removed);
            sendMineralMessage(player, mineral, "errors.economy-unavailable", stored, removed, money);
            return;
        }

        long updated = storageManager.getStored(player.getUniqueId(), mineral.key());
        sendMineralMessage(player, mineral, "events.sell-success", updated, removed, money);
    }

    private @Nullable StorageRequest resolveStorageRequest(
            @NotNull Player player,
            @NotNull MineralDefinition mineral,
            @NotNull String amountKey
    ) {
        long stored = storageManager.getStored(player.getUniqueId(), mineral.key());
        if (stored <= 0L) {
            sendMineralMessage(player, mineral, "errors.empty-storage", stored, 0L, 0.0D);
            return null;
        }

        long requested = resolveAmount(amountKey, stored);
        if (requested <= 0L) {
            return null;
        }
        if (requested > stored) {
            sendMineralMessage(player, mineral, "errors.not-enough-storage", stored, requested, 0.0D);
            return null;
        }
        return new StorageRequest(stored, requested);
    }

    private void setInfoItem(
            @NotNull Player player,
            @NotNull Inventory inventory,
            @NotNull MineralDefinition mineral,
            long stored
    ) {
        FileConfiguration gui = configManager.getGuiConfig();
        String path = "action.info-item";
        int slot = gui.getInt("action.info-slot", 13);
        if (slot < 0 || slot >= inventory.getSize()) {
            return;
        }

        Material material = resolveGuiMaterial(gui, path, mineral.material());
        String name = gui.getString(path + ".name", mineral.displayName());
        List<String> lore = gui.getStringList(path + ".lore");
        Map<String, String> placeholders = placeholders(player, mineral, stored, 0L, 0.0D);
        ItemStack item = createItem(material, name, lore, placeholders, mineralComponentPlaceholders(mineral));
        applyMojangFallbackName(item, mineral, name, placeholders, material);
        item.setAmount(1);
        inventory.setItem(slot, item);
    }

    private void setAmountButtons(
            @NotNull Player player,
            @NotNull Inventory inventory,
            @NotNull ActionMenuHolder holder,
            @NotNull MineralDefinition mineral,
            long stored,
            @NotNull String path,
            @NotNull ActionMenuHolder.ActionType actionType
    ) {
        FileConfiguration gui = configManager.getGuiConfig();
        ConfigurationSection slots = gui.getConfigurationSection(path + ".slots");
        if (slots == null) {
            return;
        }

        Material baseMaterial = parseMaterial(gui.getString(path + ".material", "STONE"), Material.STONE);
        String nameTemplate = gui.getString(path + ".name", "&f" + actionType.name());
        List<String> loreTemplate = gui.getStringList(path + ".lore");

        for (String amountKey : slots.getKeys(false)) {
            int slot = slots.getInt(amountKey, -1);
            if (slot < 0 || slot >= inventory.getSize()) {
                continue;
            }

            long parsedAmount = parseAmountKey(amountKey);
            long amountValue = parseAmountForDisplay(amountKey);
            String rawAmountLabel = normalizeAmountLabel(amountKey);
            String amountLabel = resolveAmountLabel(gui, path, amountKey, rawAmountLabel);
            String amountPrefix = parsedAmount == -1L ? "" : "x";
            long placeholderAmount = parsedAmount == -1L ? stored : amountValue;
            double placeholderMoney = actionType == ActionMenuHolder.ActionType.SELL
                    ? placeholderAmount * mineral.sellPrice()
                    : 0.0D;
            Map<String, String> placeholders = placeholders(player, mineral, stored, placeholderAmount, placeholderMoney);
            placeholders.put("amount", amountLabel);
            placeholders.put("amount_raw", rawAmountLabel);
            placeholders.put("amount_prefix", amountPrefix);
            placeholders.put("amount_with_x", amountPrefix + amountLabel);

            Material material = resolveAmountButtonMaterial(gui, path, amountKey, baseMaterial);
            ItemStack button = createItem(
                    material,
                    nameTemplate,
                    loreTemplate,
                    placeholders,
                    mineralComponentPlaceholders(mineral)
            );
            button.setAmount(toDisplayStackAmount(amountValue, material));
            inventory.setItem(slot, button);
            holder.bindAction(slot, new ActionMenuHolder.ActionButton(actionType, amountKey));
        }
    }

    private void setSingleButton(
            @NotNull Player player,
            @NotNull Inventory inventory,
            @NotNull ActionMenuHolder holder,
            @NotNull MineralDefinition mineral,
            long stored,
            @NotNull String path,
            @NotNull ActionMenuHolder.ActionType actionType
    ) {
        FileConfiguration gui = configManager.getGuiConfig();
        int slot = gui.getInt(path + ".slot", -1);
        if (slot < 0 || slot >= inventory.getSize()) {
            return;
        }

        Material material = parseMaterial(gui.getString(path + ".material", "STONE"), Material.STONE);
        String name = gui.getString(path + ".name", "&f" + actionType.name());
        List<String> lore = gui.getStringList(path + ".lore");
        ItemStack button = createItem(
                material,
                name,
                lore,
                placeholders(player, mineral, stored, stored, stored * mineral.sellPrice()),
                mineralComponentPlaceholders(mineral)
        );
        inventory.setItem(slot, button);
        holder.bindAction(slot, new ActionMenuHolder.ActionButton(actionType, ""));
    }

    private void applyDecorations(@NotNull Inventory inventory, @NotNull String path) {
        applyDecorations(inventory, configManager.getGuiConfig(), path);
    }

    private void applyDecorations(
            @NotNull Inventory inventory,
            @NotNull FileConfiguration gui,
            @NotNull String path
    ) {
        List<Map<?, ?>> decorations = gui.getMapList(path);
        if (decorations.isEmpty()) {
            return;
        }

        for (Map<?, ?> decoration : decorations) {
            String materialName = valueAsString(decoration.get("material"), "GRAY_STAINED_GLASS_PANE");
            Material material = parseMaterial(materialName, Material.GRAY_STAINED_GLASS_PANE);
            String name = valueAsString(decoration.get("name"), " ");
            List<String> lore = valueAsStringList(decoration.get("lore"));
            Set<Integer> slots = SlotParser.parseSlots(decoration.get("slots"), inventory.getSize());
            if (slots.isEmpty()) {
                continue;
            }

            ItemStack item = createItem(material, name, lore, Map.of(), Map.of());
            for (int slot : slots) {
                inventory.setItem(slot, item);
            }
        }
    }

    private void applyMineralSlotDecorations(
            @NotNull Inventory inventory,
            @NotNull List<Integer> mineralSlots
    ) {
        if (mineralSlots.isEmpty()) {
            return;
        }

        FileConfiguration gui = configManager.getGuiConfig();
        List<Map<?, ?>> decorations = gui.getMapList("main.mineral-slot-decorations");
        if (decorations.isEmpty() && gui.isConfigurationSection("main.mineral-slot-decoration")) {
            ConfigurationSection section = gui.getConfigurationSection("main.mineral-slot-decoration");
            if (section != null) {
                decorations = List.of(section.getValues(false));
            }
        }
        if (decorations.isEmpty()) {
            return;
        }

        Set<Integer> mineralSlotSet = new HashSet<>(mineralSlots);
        for (Map<?, ?> decoration : decorations) {
            String materialName = valueAsString(decoration.get("material"), "GRAY_STAINED_GLASS_PANE");
            Material material = parseMaterial(materialName, Material.GRAY_STAINED_GLASS_PANE);
            String name = valueAsString(decoration.get("name"), " ");
            List<String> lore = valueAsStringList(decoration.get("lore"));

            Set<Integer> targetSlots = new HashSet<>(mineralSlotSet);
            Set<Integer> configuredSlots = SlotParser.parseSlots(decoration.get("slots"), inventory.getSize());
            if (!configuredSlots.isEmpty()) {
                targetSlots.retainAll(configuredSlots);
            }

            if (targetSlots.isEmpty()) {
                continue;
            }

            ItemStack item = createItem(material, name, lore, Map.of(), Map.of());
            for (int slot : targetSlots) {
                ItemStack current = inventory.getItem(slot);
                if (current != null && current.getType() != Material.AIR) {
                    continue;
                }
                inventory.setItem(slot, item);
            }
        }
    }

    private void setMainSpecialButtons(
            @NotNull Player player,
            @NotNull MainMenuHolder holder,
            @NotNull Inventory inventory,
            int page,
            int totalPages,
            int totalMinerals,
            @NotNull SortState sortState
    ) {
        Map<String, String> placeholders = mainMenuPlaceholders(player, totalMinerals, page, totalPages);
        addMaterialLimitPlaceholders(player, placeholders);
        addHopperSettingPlaceholders(player, placeholders);
        addSortPlaceholders(placeholders, sortState);
        setMainButton(inventory, holder, "main.close-button", MainMenuHolder.MainActionType.CLOSE_MENU, placeholders);
        setMainButton(inventory, holder, "main.settings-button", MainMenuHolder.MainActionType.OPEN_SETTINGS, placeholders);
        setMainButton(inventory, holder, "main.deposit-all-button", MainMenuHolder.MainActionType.DEPOSIT_ALL_FROM_INVENTORY, placeholders);
        setMainButton(inventory, holder, "main.add-material-button", MainMenuHolder.MainActionType.OPEN_ADD_MATERIAL, placeholders);
        setMainButton(inventory, holder, "main.sort-button", MainMenuHolder.MainActionType.SORT, placeholders);
        setMainButton(inventory, holder, "main.previous-page-button", MainMenuHolder.MainActionType.PREVIOUS_PAGE, placeholders);
        setMainButton(inventory, holder, "main.next-page-button", MainMenuHolder.MainActionType.NEXT_PAGE, placeholders);
    }

    private void setMainButton(
            @NotNull Inventory inventory,
            @NotNull MainMenuHolder holder,
            @NotNull String path,
            @NotNull MainMenuHolder.MainActionType actionType,
            @NotNull Map<String, String> placeholders
    ) {
        FileConfiguration gui = configManager.getGuiConfig();
        int defaultSlot = switch (actionType) {
            case CLOSE_MENU -> 49;
            case OPEN_SETTINGS -> 52;
            case DEPOSIT_ALL_FROM_INVENTORY -> 1;
            case OPEN_ADD_MATERIAL -> 8;
            case SORT -> 3;
            case PREVIOUS_PAGE -> 47;
            case NEXT_PAGE -> 51;
        };
        int slot = gui.getInt(path + ".slot", defaultSlot);
        if (slot < 0 || slot >= inventory.getSize()) {
            return;
        }

        Material defaultMaterial = switch (actionType) {
            case CLOSE_MENU -> Material.BARRIER;
            case OPEN_SETTINGS -> Material.COMPARATOR;
            case DEPOSIT_ALL_FROM_INVENTORY -> Material.CHEST;
            case OPEN_ADD_MATERIAL -> Material.CHEST_MINECART;
            case SORT -> Material.HOPPER;
            case PREVIOUS_PAGE -> Material.ARROW;
            case NEXT_PAGE -> Material.SPECTRAL_ARROW;
        };
        String defaultName = switch (actionType) {
            case CLOSE_MENU -> "&cDong";
            case OPEN_SETTINGS -> "&bCai Dat Kho";
            case DEPOSIT_ALL_FROM_INVENTORY -> "&eCat Het";
            case OPEN_ADD_MATERIAL -> "&aThem Vat Lieu";
            case SORT -> "&eSap Xep: &f{sort_mode} &7({sort_order_symbol})";
            case PREVIOUS_PAGE -> "&eTrang truoc";
            case NEXT_PAGE -> "&eTrang sau";
        };
        List<String> defaultLore = switch (actionType) {
            case CLOSE_MENU -> List.of("&7Dong giao dien kho.");
            case OPEN_SETTINGS -> List.of(
                    "&7Mo giao dien cai dat kho.",
                    "&7Tu Dong Nhat: {setting_auto_pickup}",
                    "&7Dao Vao Kho: {setting_mine_to_storage}",
                    "&7Thong Bao: {setting_notify}"
            );
            case DEPOSIT_ALL_FROM_INVENTORY -> List.of("&7Cat toan bo vat pham lien quan", "&7den cac vat pham dang luu kho.");
            case OPEN_ADD_MATERIAL -> List.of("&7Mo GUI dang &fDispenser", "&7de tha item vao kho.");
            case SORT -> List.of(
                    "&7Kieu sap xep hien tai: &f{sort_mode}",
                    "&7Chuot trai: &fDoi kieu (&e{sort_next_mode}&f)",
                    "&7Chuot phai: &fDao chieu (&e{sort_order}&f)"
            );
            case PREVIOUS_PAGE -> List.of("&7Quay ve trang truoc");
            case NEXT_PAGE -> List.of("&7Sang trang tiep theo");
        };

        ItemStack button = createConfiguredButton(gui, path, defaultMaterial, defaultName, defaultLore, placeholders);
        inventory.setItem(slot, button);
        holder.bindAction(slot, actionType);
    }

    private void setSettingsButton(
            @NotNull Inventory inventory,
            @NotNull HopperSettingsMenuHolder holder,
            @NotNull FileConfiguration gui,
            @NotNull String path,
            @NotNull HopperSettingsMenuHolder.SettingsActionType actionType,
            @NotNull Map<String, String> placeholders
    ) {
        int defaultSlot = switch (actionType) {
            case TOGGLE_AUTO_PICKUP -> 11;
            case TOGGLE_MINE_TO_STORAGE -> 13;
            case TOGGLE_NOTIFY -> 15;
            case BACK_TO_MAIN -> 22;
        };
        int slot = gui.getInt(path + ".slot", defaultSlot);
        if (slot < 0 || slot >= inventory.getSize()) {
            return;
        }

        Material defaultMaterial = switch (actionType) {
            case TOGGLE_AUTO_PICKUP -> Material.HOPPER;
            case TOGGLE_MINE_TO_STORAGE -> Material.DIAMOND_PICKAXE;
            case TOGGLE_NOTIFY -> Material.BELL;
            case BACK_TO_MAIN -> Material.ARROW;
        };
        String defaultName = switch (actionType) {
            case TOGGLE_AUTO_PICKUP -> "&eTự Động Nhặt: {setting_auto_pickup}";
            case TOGGLE_MINE_TO_STORAGE -> "&eĐào Vào Kho: {setting_mine_to_storage}";
            case TOGGLE_NOTIFY -> "&eThông Báo: {setting_notify}";
            case BACK_TO_MAIN -> "&cQuay Lại";
        };
        List<String> defaultLore = switch (actionType) {
            case TOGGLE_AUTO_PICKUP -> List.of("&7Bật/Tắt tự động đưa vật phẩm nhặt được vào kho.");
            case TOGGLE_MINE_TO_STORAGE -> List.of("&7Bật/Tắt đưa khoáng sản đào được vào kho.");
            case TOGGLE_NOTIFY -> List.of("&7Bật/Tắt thông báo vật phẩm được đưa vào kho.");
            case BACK_TO_MAIN -> List.of("&7Quay lại giao diện kho chính.");
        };

        ItemStack button = createConfiguredButton(gui, path, defaultMaterial, defaultName, defaultLore, placeholders);
        inventory.setItem(slot, button);
        holder.bindAction(slot, actionType);
    }

    private @NotNull ItemStack createConfiguredButton(
            @NotNull FileConfiguration gui,
            @NotNull String path,
            @NotNull Material defaultMaterial,
            @NotNull String defaultName,
            @NotNull List<String> defaultLore,
            @NotNull Map<String, String> placeholders
    ) {
        Material material = parseMaterial(gui.getString(path + ".material", defaultMaterial.name()), defaultMaterial);
        String name = gui.getString(path + ".name", defaultName);
        List<String> lore = gui.contains(path + ".lore") ? gui.getStringList(path + ".lore") : defaultLore;
        return createItem(material, name, lore, placeholders, Map.of());
    }

    private void setMainPlayerHead(
            @NotNull Player player,
            @NotNull Inventory inventory,
            int page,
            int totalPages,
            int totalMinerals,
            @NotNull SortState sortState
    ) {
        FileConfiguration gui = configManager.getGuiConfig();
        String path = "main.player-head";
        if (!gui.getBoolean(path + ".enabled", true)) {
            return;
        }

        int slot = gui.getInt(path + ".slot", 4);
        if (slot < 0 || slot >= inventory.getSize()) {
            return;
        }

        long totalStored = 0L;
        int usedMinerals = 0;
        long totalLimit = 0L;
        boolean hasUnlimited = false;
        for (MineralDefinition mineral : configManager.getMinerals()) {
            long stored = storageManager.getStored(player.getUniqueId(), mineral.key());
            totalStored += stored;
            if (stored > 0L) {
                usedMinerals++;
            }

            long playerLimit = storageManager.getMaterialStorageLimit(player.getUniqueId(), mineral.key());
            if (playerLimit < 0L) {
                hasUnlimited = true;
                continue;
            }
            totalLimit += playerLimit;
        }

        Map<String, String> placeholders = mainMenuPlaceholders(player, totalMinerals, page, totalPages);
        addMaterialLimitPlaceholders(player, placeholders);
        addSortPlaceholders(placeholders, sortState);
        placeholders.put("total_stored", configManager.formatNumber(totalStored));
        placeholders.put("total_stored_raw", String.valueOf(totalStored));
        placeholders.put("used_minerals", String.valueOf(usedMinerals));
        placeholders.put("total_limit", hasUnlimited ? "∞" : configManager.formatNumber(totalLimit));
        placeholders.put("total_limit_raw", hasUnlimited ? "-1" : String.valueOf(totalLimit));

        Material material = parseMaterial(gui.getString(path + ".material", "PLAYER_HEAD"), Material.PLAYER_HEAD);
        String name = gui.getString(path + ".name", "&f{player}");
        List<String> lore = gui.contains(path + ".lore")
                ? gui.getStringList(path + ".lore")
                : List.of(
                "&7Tổng khoáng sản: &f{total_minerals}",
                "&7Đang dùng kho: &f{used_minerals}",
                "&7Tổng vật liệu: &a{total_stored}",
                "&7Tổng giới hạn: &e{total_limit}"
        );
        ItemStack head = createItem(material, name, lore, placeholders, Map.of(), player);
        inventory.setItem(slot, head);
    }

    private @NotNull Set<Integer> resolveAddMaterialBlockedSlots(int inventorySize) {
        FileConfiguration gui = configManager.getGuiConfig();
        Set<Integer> inputSlots = new HashSet<>(SlotParser.parseSlots(
                gui.get("main.add-material-menu.input-slots"),
                inventorySize
        ));
        if (inputSlots.isEmpty()) {
            for (int slot = 0; slot < inventorySize; slot++) {
                inputSlots.add(slot);
            }
        }

        Set<Integer> blocked = new HashSet<>();
        for (int slot = 0; slot < inventorySize; slot++) {
            if (!inputSlots.contains(slot)) {
                blocked.add(slot);
            }
        }
        return blocked;
    }

    private @NotNull List<String> resolveAddMaterialBlacklistRules() {
        List<String> rules = new ArrayList<>();
        Object raw = configManager.getGuiConfig().get("main.add-material-menu.blacklist-materials");
        if (raw instanceof List<?> list) {
            for (Object entry : list) {
                if (entry == null) {
                    continue;
                }
                addMaterialBlacklistRules(rules, entry.toString());
            }
            return rules;
        }

        if (raw != null) {
            addMaterialBlacklistRules(rules, raw.toString());
        }
        return rules;
    }

    private void addMaterialBlacklistRules(@NotNull List<String> rules, @NotNull String rawValue) {
        for (String part : rawValue.split(",")) {
            String normalized = part.trim().toUpperCase(Locale.ROOT);
            if (!normalized.isEmpty()) {
                rules.add(normalized);
            }
        }
    }

    private boolean isMaterialBlacklisted(@NotNull Material material, @NotNull List<String> rules) {
        if (rules.isEmpty()) {
            return false;
        }

        String materialName = material.name();
        for (String rule : rules) {
            if (rule.isEmpty()) {
                continue;
            }

            if (rule.startsWith("_") && materialName.endsWith(rule)) {
                return true;
            }
            if (rule.endsWith("_") && materialName.startsWith(rule)) {
                return true;
            }
            if (rule.contains("*") && wildcardMaterialMatch(materialName, rule)) {
                return true;
            }

            Material exact = parseMaterial(rule, Material.AIR);
            if (exact == material) {
                return true;
            }
        }
        return false;
    }

    private boolean wildcardMaterialMatch(@NotNull String materialName, @NotNull String rule) {
        StringBuilder regex = new StringBuilder("^");
        String[] parts = rule.split("\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            regex.append(Pattern.quote(parts[i]));
            if (i + 1 < parts.length) {
                regex.append(".*");
            }
        }
        regex.append("$");
        return materialName.matches(regex.toString());
    }

    private boolean requiresDynamicMaterialSlot(@NotNull java.util.UUID playerId, @NotNull Material material) {
        MineralDefinition mineral = configManager.getMineralByMaterial(material);
        if (mineral == null) {
            return true;
        }
        if (!configManager.isDynamicMineral(mineral.key())) {
            return false;
        }
        return storageManager.needsDynamicMaterialUnlock(playerId, mineral.key());
    }

    private @NotNull Set<Material> collectPendingDynamicMaterials(
            @NotNull java.util.UUID playerId,
            @NotNull Inventory addMaterialInventory
    ) {
        Set<Material> pending = new HashSet<>();
        if (!(addMaterialInventory.getHolder() instanceof AddMaterialMenuHolder holder)) {
            return pending;
        }

        for (int slot = 0; slot < addMaterialInventory.getSize(); slot++) {
            if (holder.isBlockedSlot(slot)) {
                continue;
            }

            ItemStack stack = addMaterialInventory.getItem(slot);
            if (stack == null || stack.getType() == Material.AIR || stack.getAmount() <= 0) {
                continue;
            }
            if (!isVanillaStorageItem(stack)) {
                continue;
            }
            if (requiresDynamicMaterialSlot(playerId, stack.getType())) {
                pending.add(stack.getType());
            }
        }
        return pending;
    }

    private @NotNull SortState resolveSortState(@NotNull UUID playerId) {
        SortState existing = sortStates.get(playerId);
        if (existing != null) {
            return existing;
        }

        SortState created = loadDefaultSortState();
        sortStates.put(playerId, created);
        return created;
    }

    private void cycleSortMode(@NotNull UUID playerId) {
        SortState current = resolveSortState(playerId);
        sortStates.put(playerId, new SortState(current.mode().next(), false));
    }

    private void toggleSortDirection(@NotNull UUID playerId) {
        SortState current = resolveSortState(playerId);
        sortStates.put(playerId, new SortState(current.mode(), !current.descending()));
    }

    private @NotNull SortState loadDefaultSortState() {
        FileConfiguration gui = configManager.getGuiConfig();
        String rawMode = gui.getString("main.sort.default-mode", "id");
        boolean descending = gui.getBoolean("main.sort.default-descending", false);
        return new SortState(parseSortMode(rawMode), descending);
    }

    private @NotNull SortMode parseSortMode(@Nullable String rawMode) {
        if (rawMode == null) {
            return SortMode.ID;
        }

        String normalized = rawMode.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "stored", "amount", "quantity", "soluong", "so-luong" -> SortMode.STORED;
            case "price", "sell", "giaban", "gia-ban" -> SortMode.PRICE;
            default -> SortMode.ID;
        };
    }

    private void sortMinerals(
            @NotNull UUID playerId,
            @NotNull List<MineralDefinition> minerals,
            @NotNull SortState sortState,
            @NotNull Map<String, Long> storedCache
    ) {
        Comparator<MineralDefinition> comparator = switch (sortState.mode()) {
            case STORED -> Comparator.comparingLong((MineralDefinition mineral) -> storedCache.computeIfAbsent(
                            mineral.key(),
                            key -> storageManager.getStored(playerId, key)
                    ))
                    .thenComparing(mineral -> mineral.key().toLowerCase(Locale.ROOT));
            case PRICE -> Comparator.comparingDouble(MineralDefinition::sellPrice)
                    .thenComparing(mineral -> mineral.key().toLowerCase(Locale.ROOT));
            case ID -> Comparator.comparing(mineral -> mineral.key().toLowerCase(Locale.ROOT));
        };

        if (sortState.descending()) {
            comparator = comparator.reversed();
        }
        minerals.sort(comparator);
    }

    private void addSortPlaceholders(@NotNull Map<String, String> placeholders, @NotNull SortState sortState) {
        SortMode nextMode = sortState.mode().next();
        placeholders.put("sort_mode_key", sortState.mode().key());
        placeholders.put("sort_mode", sortState.mode().displayName());
        placeholders.put("sort_next_mode_key", nextMode.key());
        placeholders.put("sort_next_mode", nextMode.displayName());
        placeholders.put("sort_order_key", sortState.descending() ? "desc" : "asc");
        placeholders.put("sort_order", sortState.descending() ? "Giam dan" : "Tang dan");
        placeholders.put("sort_order_symbol", sortState.descending() ? "DESC" : "ASC");

        placeholders.put("sort_selected_id", sortState.mode() == SortMode.ID ? "&aON" : "&7OFF");
        placeholders.put("sort_selected_stored", sortState.mode() == SortMode.STORED ? "&aON" : "&7OFF");
        placeholders.put("sort_selected_price", sortState.mode() == SortMode.PRICE ? "&aON" : "&7OFF");
    }

    public boolean isVanillaStorageItem(@Nullable ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR || stack.getAmount() <= 0) {
            return false;
        }
        return !isNonVanillaAddMaterialItem(stack);
    }

    private boolean isNonVanillaAddMaterialItem(@NotNull ItemStack stack) {
        if (!stack.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return false;
        }

        if (meta.hasEnchants() || meta.hasLore() || meta.hasDisplayName() || meta.hasItemName()) {
            return true;
        }
        if (!meta.getItemFlags().isEmpty()) {
            return true;
        }
        if (meta.hasCustomModelData() || meta.isUnbreakable()) {
            return true;
        }
        return !meta.getPersistentDataContainer().getKeys().isEmpty();
    }

    private @NotNull Map<String, String> mainMenuPlaceholders(
            @NotNull Player player,
            int totalMinerals,
            int page,
            int totalPages
    ) {
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("player", player.getName());
        placeholders.put("page", String.valueOf(page + 1));
        placeholders.put("page_raw", String.valueOf(page));
        placeholders.put("total_pages", String.valueOf(Math.max(totalPages, 1)));
        placeholders.put("total_pages_raw", String.valueOf(Math.max(totalPages, 1)));
        placeholders.put("total_minerals", String.valueOf(Math.max(totalMinerals, 0)));
        return placeholders;
    }

    private void addMaterialLimitPlaceholders(@NotNull Player player, @NotNull Map<String, String> placeholders) {
        long totalLimit = resolveTotalMaterialLimit(storageManager.getAddMaterialLimit(player.getUniqueId()));
        long totalUsed = resolveTotalMaterialUsed(storageManager.getUnlockedDynamicMaterialCount(player.getUniqueId()));
        long remaining = totalLimit < 0L ? -1L : Math.max(0L, totalLimit - totalUsed);

        placeholders.put("dynamic_material_limit", totalLimit < 0L ? "∞" : configManager.formatNumber(totalLimit));
        placeholders.put("dynamic_material_limit_raw", String.valueOf(totalLimit));
        placeholders.put("dynamic_material_used", configManager.formatNumber(totalUsed));
        placeholders.put("dynamic_material_used_raw", String.valueOf(totalUsed));
        placeholders.put("dynamic_material_remaining", remaining < 0L ? "∞" : configManager.formatNumber(remaining));
        placeholders.put("dynamic_material_remaining_raw", String.valueOf(remaining));
        placeholders.put(
                "dynamic_material_usage",
                configManager.formatNumber(totalUsed) + "/" + (totalLimit < 0L ? "∞" : configManager.formatNumber(totalLimit))
        );
        placeholders.put(
                "dynamic_material_usage_raw",
                totalUsed + "/" + (totalLimit < 0L ? "-1" : String.valueOf(totalLimit))
        );
    }

    private void addHopperSettingPlaceholders(@NotNull Player player, @NotNull Map<String, String> placeholders) {
        boolean autoPickup = storageManager.isAutoPickupEnabled(player.getUniqueId());
        boolean mineToStorage = storageManager.isMineToStorageEnabled(player.getUniqueId());
        boolean notify = storageManager.isMineNotifyEnabled(player.getUniqueId());

        placeholders.put("setting_auto_pickup", coloredStatusText(autoPickup));
        placeholders.put("setting_auto_pickup_plain", plainStatusText(autoPickup));
        placeholders.put("setting_auto_pickup_raw", String.valueOf(autoPickup));

        placeholders.put("setting_mine_to_storage", coloredStatusText(mineToStorage));
        placeholders.put("setting_mine_to_storage_plain", plainStatusText(mineToStorage));
        placeholders.put("setting_mine_to_storage_raw", String.valueOf(mineToStorage));

        placeholders.put("setting_notify", coloredStatusText(notify));
        placeholders.put("setting_notify_plain", plainStatusText(notify));
        placeholders.put("setting_notify_raw", String.valueOf(notify));
    }

    private @NotNull String plainStatusText(boolean enabled) {
        return enabled ? "BẬT" : "TẮT";
    }

    private @NotNull String coloredStatusText(boolean enabled) {
        return enabled ? "&aBẬT" : "&cTẮT";
    }

    private long resolveTotalMaterialLimit(int dynamicMaterialLimit) {
        if (dynamicMaterialLimit < 0) {
            return -1L;
        }
        return dynamicMaterialLimit;
    }

    private long resolveTotalMaterialUsed(int unlockedDynamicMaterials) {
        return (long) unlockedDynamicMaterials + configManager.getDefaultMaterialCount();
    }

    private void notifyAddMaterialLimitReached(@NotNull Player player, long limit, long used) {
        String limitText = limit < 0 ? "∞" : configManager.formatNumber(limit);
        configManager.send(player, "errors.add-material-limit-reached", Map.of(
                "limit", limitText,
                "limit_raw", String.valueOf(limit),
                "used", configManager.formatNumber(used),
                "used_raw", String.valueOf(used)
        ));
    }

    private boolean rejectWhenNoDynamicMaterialSlot(
            @NotNull Player player,
            @NotNull ItemStack stack,
            int dynamicMaterialLimit,
            int unlockedDynamicMaterials,
            @NotNull AddMaterialCloseState closeState
    ) {
        long totalLimit = resolveTotalMaterialLimit(dynamicMaterialLimit);
        long totalUsed = resolveTotalMaterialUsed(unlockedDynamicMaterials);
        boolean noSlotAvailable = totalLimit >= 0L && totalUsed >= totalLimit;
        if (!noSlotAvailable) {
            return false;
        }

        closeState.totalReturned += returnItemToPlayer(player, stack.clone());
        if (!closeState.notifiedMaterialLimit) {
            notifyAddMaterialLimitReached(player, totalLimit, totalUsed);
            closeState.notifiedMaterialLimit = true;
        }
        return true;
    }

    private @NotNull ItemStack buildMainMineralItem(@NotNull Player player, @NotNull MineralDefinition mineral, long stored) {
        FileConfiguration gui = configManager.getGuiConfig();
        String path = "main.mineral-item";
        Material material = resolveGuiMaterial(gui, path, mineral.material());
        String name = gui.getString(path + ".name", mineral.displayName());
        List<String> lore = gui.getStringList(path + ".lore");
        Map<String, String> placeholders = placeholders(player, mineral, stored, stored, stored * mineral.sellPrice());
        ItemStack item = createItem(material, name, lore, placeholders, mineralComponentPlaceholders(mineral));
        applyMojangFallbackName(item, mineral, name, placeholders, material);
        return item;
    }

    private @NotNull ItemStack createItem(
            @NotNull Material material,
            @Nullable String name,
            @NotNull List<String> lore,
            @NotNull Map<String, String> placeholders,
            @NotNull Map<String, Component> componentPlaceholders
    ) {
        return createItem(material, name, lore, placeholders, componentPlaceholders, null);
    }

    private @NotNull ItemStack createItem(
            @NotNull Material material,
            @Nullable String name,
            @NotNull List<String> lore,
            @NotNull Map<String, String> placeholders,
            @NotNull Map<String, Component> componentPlaceholders,
            @Nullable Player skullOwner
    ) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }

        if (name != null && !name.isEmpty()) {
            meta.displayName(TextUtil.component(name, placeholders, componentPlaceholders));
        }
        if (!lore.isEmpty()) {
            meta.lore(TextUtil.componentList(lore, placeholders, componentPlaceholders));
        }
        if (material == Material.PLAYER_HEAD && meta instanceof SkullMeta skullMeta && skullOwner != null) {
            skullMeta.setOwningPlayer(skullOwner);
        }

        item.setItemMeta(meta);
        return item;
    }

    private long countMaterial(@NotNull Player player, @NotNull Material material) {
        long count = 0L;
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack item = inventory.getItem(i);
            if (item != null && item.getType() == material && isVanillaStorageItem(item)) {
                count += item.getAmount();
            }
        }
        return count;
    }

    private long removeMaterial(@NotNull Player player, @NotNull Material material, long amount) {
        long removed = 0L;
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < 36 && removed < amount; i++) {
            ItemStack item = inventory.getItem(i);
            if (item == null || item.getType() != material || !isVanillaStorageItem(item)) {
                continue;
            }

            int take = (int) Math.min(item.getAmount(), amount - removed);
            if (take >= item.getAmount()) {
                inventory.setItem(i, null);
            } else {
                item.setAmount(item.getAmount() - take);
            }
            removed += take;
        }
        return removed;
    }

    private long availableCapacity(@NotNull Player player, @NotNull Material material) {
        long capacity = 0L;
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack item = inventory.getItem(i);
            if (item == null || item.getType() == Material.AIR) {
                capacity += material.getMaxStackSize();
            } else if (item.getType() == material) {
                capacity += item.getMaxStackSize() - item.getAmount();
            }
        }
        return capacity;
    }

    private long addMaterial(@NotNull Player player, @NotNull Material material, long amount) {
        long added = 0L;
        int maxStack = material.getMaxStackSize();

        while (amount > 0L) {
            int stackSize = (int) Math.min(maxStack, amount);
            ItemStack stack = new ItemStack(material, stackSize);
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(stack);
            int notAdded = leftovers.values().stream().mapToInt(ItemStack::getAmount).sum();
            int inserted = stackSize - notAdded;
            if (inserted <= 0) {
                break;
            }

            added += inserted;
            amount -= inserted;
            if (inserted < stackSize) {
                break;
            }
        }

        return added;
    }

    private long returnItemToPlayer(@NotNull Player player, @NotNull ItemStack item) {
        int amount = Math.max(0, item.getAmount());
        if (amount == 0) {
            return 0L;
        }

        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item);
        for (ItemStack leftover : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
        return amount;
    }

    private long resolveAmount(@NotNull String amountKey, long allValue) {
        long amount = parseAmountKey(amountKey);
        if (amount == -1L) {
            return allValue;
        }
        return amount;
    }

    private long parseAmountKey(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return 0L;
        }

        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if ("ALL".equals(normalized)) {
            return -1L;
        }

        normalized = normalized.replace("X", "");
        try {
            long value = Long.parseLong(normalized);
            return Math.max(value, 0L);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private long parseAmountForDisplay(@NotNull String raw) {
        long parsed = parseAmountKey(raw);
        return Math.max(parsed, 0L);
    }

    private @NotNull String normalizeAmountLabel(@NotNull String raw) {
        long parsed = parseAmountKey(raw);
        if (parsed == -1L) {
            return "ALL";
        }
        if (parsed > 0L) {
            return String.valueOf(parsed);
        }
        return raw;
    }

    private @NotNull Map<String, String> placeholders(
            @Nullable Player player,
            @NotNull MineralDefinition mineral,
            long stored,
            long amount,
            double money
    ) {
        Map<String, String> placeholders = new HashMap<>();
        String mineralDisplay = mineral.customDisplayNameOrEmpty();
        String mineralPlain = MineralNameUtil.resolvePlainName(mineral);
        long maxStorage = player == null
                ? mineral.maxStorage()
                : storageManager.getMaterialStorageLimit(player.getUniqueId(), mineral.key());
        long remaining = maxStorage < 0L ? -1L : Math.max(0L, maxStorage - stored);
        String limitText = maxStorage < 0L ? "∞" : configManager.formatNumber(maxStorage);
        String remainingText = remaining < 0L ? "∞" : configManager.formatNumber(remaining);

        placeholders.put("player", player == null ? "" : player.getName());
        placeholders.put("key", mineral.key());
        placeholders.put("mineral", mineralDisplay);
        placeholders.put("mineral_plain", mineralPlain);
        placeholders.put("stored", configManager.formatNumber(stored));
        placeholders.put("stored_raw", String.valueOf(stored));
        placeholders.put("amount", configManager.formatNumber(amount));
        placeholders.put("amount_raw", String.valueOf(amount));
        placeholders.put("price", configManager.formatNumber(mineral.sellPrice()));
        placeholders.put("price_raw", String.format(Locale.US, "%.2f", mineral.sellPrice()));
        placeholders.put("money", configManager.formatNumber(money));
        placeholders.put("money_raw", String.format(Locale.US, "%.2f", money));
        placeholders.put("limit", limitText);
        placeholders.put("limit_raw", String.valueOf(maxStorage));
        placeholders.put("remaining", remainingText);
        placeholders.put("remaining_raw", String.valueOf(remaining));

        return placeholders;
    }

    private @NotNull Material parseMaterial(@Nullable String materialName, @NotNull Material fallback) {
        if (materialName == null || materialName.isBlank()) {
            return fallback;
        }
        String normalized = materialName.toUpperCase(Locale.ROOT).trim();
        if (normalized.equals("HEAD_PLAYER") || normalized.equals("PLAYER_HEAD_ITEM")) {
            return Material.PLAYER_HEAD;
        }

        Material material = Material.matchMaterial(normalized);
        return material == null ? fallback : material;
    }

    private @NotNull Material resolveGuiMaterial(
            @NotNull FileConfiguration gui,
            @NotNull String path,
            @NotNull Material mineralMaterial
    ) {
        if (gui.getBoolean(path + ".use-mineral-icon", true)) {
            return mineralMaterial;
        }
        return parseMaterial(gui.getString(path + ".material", mineralMaterial.name()), mineralMaterial);
    }

    private @NotNull Material resolveAmountButtonMaterial(
            @NotNull FileConfiguration gui,
            @NotNull String path,
            @NotNull String amountKey,
            @NotNull Material fallback
    ) {
        ConfigurationSection section = gui.getConfigurationSection(path + ".materials");
        if (section == null) {
            return fallback;
        }

        String configured = resolveSectionValue(section, amountKey);
        return parseMaterial(configured, fallback);
    }

    private @NotNull String resolveSellButtonsPath(@NotNull FileConfiguration gui) {
        ConfigurationSection sellSlots = gui.getConfigurationSection("action.sell.slots");
        if (sellSlots != null && !sellSlots.getKeys(false).isEmpty()) {
            return "action.sell";
        }
        return "action.deposit";
    }

    private @NotNull String resolveAmountLabel(
            @NotNull FileConfiguration gui,
            @NotNull String path,
            @NotNull String amountKey,
            @NotNull String fallback
    ) {
        ConfigurationSection section = gui.getConfigurationSection(path + ".amount-labels");
        if (section == null) {
            return fallback;
        }

        String configured = resolveSectionValue(section, amountKey);
        if (configured == null || configured.isBlank()) {
            return fallback;
        }
        return configured;
    }

    private @Nullable String resolveSectionValue(@NotNull ConfigurationSection section, @NotNull String key) {
        String configured = section.getString(key);
        if (configured != null) {
            return configured;
        }

        String upper = key.toUpperCase(Locale.ROOT);
        if (!upper.equals(key)) {
            configured = section.getString(upper);
            if (configured != null) {
                return configured;
            }
        }

        String lower = key.toLowerCase(Locale.ROOT);
        if (!lower.equals(key)) {
            configured = section.getString(lower);
        }
        return configured;
    }

    private void sendMineralMessage(
            @NotNull Player player,
            @NotNull MineralDefinition mineral,
            @NotNull String path,
            long stored,
            long amount,
            double money
    ) {
        configManager.send(
                player,
                path,
                placeholders(player, mineral, stored, amount, money),
                mineralComponentPlaceholders(mineral)
        );
    }

    private @NotNull Map<String, Component> mineralComponentPlaceholders(@NotNull MineralDefinition mineral) {
        return Map.of("mineral_plain", MineralNameUtil.resolvePlainComponent(mineral));
    }

    private void applyMojangFallbackName(
            @NotNull ItemStack item,
            @NotNull MineralDefinition mineral,
            @Nullable String nameTemplate,
            @NotNull Map<String, String> placeholders,
            @NotNull Material material
    ) {
        if (mineral.hasCustomDisplayName() || nameTemplate == null) {
            return;
        }
        if (!nameTemplate.contains("{mineral}") || nameTemplate.contains("{mineral_plain}")) {
            return;
        }

        String templateWithoutTokens = nameTemplate
                .replace("{mineral}", "");
        boolean templateIsOnlyMineralToken = TextUtil.plain(templateWithoutTokens).isBlank();
        String rendered = TextUtil.replacePlaceholders(nameTemplate, placeholders);
        if (!templateIsOnlyMineralToken && !TextUtil.plain(rendered).isBlank()) {
            return;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        meta.displayName(Component.translatable(material.translationKey())
                .decoration(TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
    }

    private int toDisplayStackAmount(long value, @NotNull Material material) {
        int maxStack = Math.max(1, material.getMaxStackSize());
        if (value <= 0L) {
            return 1;
        }
        return (int) Math.min(maxStack, value);
    }

    private int normalizeSize(int size) {
        int bounded = Math.max(9, Math.min(54, size));
        int remainder = bounded % 9;
        return remainder == 0 ? bounded : bounded + (9 - remainder);
    }

    private @NotNull String valueAsString(@Nullable Object value, @NotNull String fallback) {
        if (value == null) {
            return fallback;
        }
        String text = value.toString();
        return text.isEmpty() ? fallback : text;
    }

    private @NotNull List<String> valueAsStringList(@Nullable Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object entry : list) {
                if (entry != null) {
                    result.add(entry.toString());
                }
            }
        }
        return result;
    }

    private enum SortMode {
        STORED("stored", "So luong"),
        ID("id", "ID"),
        PRICE("price", "Gia ban");

        private final String key;
        private final String displayName;

        SortMode(String key, String displayName) {
            this.key = key;
            this.displayName = displayName;
        }

        private @NotNull String key() {
            return key;
        }

        private @NotNull String displayName() {
            return displayName;
        }

        private @NotNull SortMode next() {
            SortMode[] modes = values();
            return modes[(ordinal() + 1) % modes.length];
        }
    }

    private record SortState(SortMode mode, boolean descending) {
    }

    private static final class AddMaterialCloseState {
        private long totalReturned;
        private boolean notifiedMaterialLimit;
        private boolean notifiedNonVanilla;
    }

    private record StorageRequest(long stored, long requested) {
    }
}
