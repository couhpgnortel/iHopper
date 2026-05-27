package dev.letrongphuoc.ihopper.gui.menu;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public final class ActionMenuHolder implements InventoryHolder {

    public enum ActionType {
        WITHDRAW,
        SELL,
        SELL_ALL,
        BACK
    }

    public record ActionButton(ActionType type, String amountKey) {
    }

    private final String mineralKey;
    private final int returnPage;
    private final Map<Integer, ActionButton> actions = new HashMap<>();
    private Inventory inventory;

    public ActionMenuHolder(String mineralKey, int returnPage) {
        this.mineralKey = mineralKey;
        this.returnPage = Math.max(returnPage, 0);
    }

    public @NotNull String getMineralKey() {
        return mineralKey;
    }

    public int getReturnPage() {
        return returnPage;
    }

    public void setInventory(@NotNull Inventory inventory) {
        this.inventory = inventory;
    }

    public void bindAction(int slot, @NotNull ActionButton actionButton) {
        this.actions.put(slot, actionButton);
    }

    public @Nullable ActionButton getAction(int slot) {
        return actions.get(slot);
    }

    @Override
    public @NotNull Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("ActionMenuHolder inventory was not initialized");
        }
        return inventory;
    }
}
