package dev.letrongphuoc.ihopper.gui.menu;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public final class HopperSettingsMenuHolder implements InventoryHolder {

    public enum SettingsActionType {
        TOGGLE_AUTO_PICKUP,
        TOGGLE_MINE_TO_STORAGE,
        TOGGLE_NOTIFY,
        BACK_TO_MAIN
    }

    private final int returnPage;
    private final Map<Integer, SettingsActionType> actions = new HashMap<>();
    private Inventory inventory;

    public HopperSettingsMenuHolder(int returnPage) {
        this.returnPage = Math.max(returnPage, 0);
    }

    public int getReturnPage() {
        return returnPage;
    }

    public void setInventory(@NotNull Inventory inventory) {
        this.inventory = inventory;
    }

    public void bindAction(int slot, @NotNull SettingsActionType actionType) {
        this.actions.put(slot, actionType);
    }

    public @Nullable SettingsActionType getAction(int slot) {
        return actions.get(slot);
    }

    @Override
    public @NotNull Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("HopperSettingsMenuHolder inventory was not initialized");
        }
        return inventory;
    }
}
