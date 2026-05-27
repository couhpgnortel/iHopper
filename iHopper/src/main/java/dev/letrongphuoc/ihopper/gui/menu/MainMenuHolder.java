package dev.letrongphuoc.ihopper.gui.menu;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public final class MainMenuHolder implements InventoryHolder {

    public enum MainActionType {
        OPEN_SETTINGS,
        OPEN_ADD_MATERIAL,
        DEPOSIT_ALL_FROM_INVENTORY,
        SORT,
        CLOSE_MENU,
        PREVIOUS_PAGE,
        NEXT_PAGE
    }

    private Inventory inventory;
    private final Map<Integer, String> mineralBySlot = new HashMap<>();
    private final Map<Integer, MainActionType> actions = new HashMap<>();
    private int page;

    public void setInventory(@NotNull Inventory inventory) {
        this.inventory = inventory;
    }

    public void bindMineral(int slot, @NotNull String mineralKey) {
        this.actions.remove(slot);
        this.mineralBySlot.put(slot, mineralKey);
    }

    public @Nullable String getMineralKey(int slot) {
        return mineralBySlot.get(slot);
    }

    public void bindAction(int slot, @NotNull MainActionType actionType) {
        this.mineralBySlot.remove(slot);
        this.actions.put(slot, actionType);
    }

    public @Nullable MainActionType getAction(int slot) {
        return actions.get(slot);
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = Math.max(page, 0);
    }

    @Override
    public @NotNull Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("MainMenuHolder inventory was not initialized");
        }
        return inventory;
    }
}
