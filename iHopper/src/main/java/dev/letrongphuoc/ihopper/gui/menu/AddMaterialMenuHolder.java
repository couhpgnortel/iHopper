package dev.letrongphuoc.ihopper.gui.menu;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Set;

public final class AddMaterialMenuHolder implements InventoryHolder {

    private final int returnPage;
    private final Set<Integer> blockedSlots = new HashSet<>();
    private Inventory inventory;

    public AddMaterialMenuHolder(int returnPage) {
        this.returnPage = Math.max(returnPage, 0);
    }

    public int getReturnPage() {
        return returnPage;
    }

    public void setInventory(@NotNull Inventory inventory) {
        this.inventory = inventory;
    }

    public void setBlockedSlots(@NotNull Set<Integer> blockedSlots) {
        this.blockedSlots.clear();
        this.blockedSlots.addAll(blockedSlots);
    }

    public boolean isBlockedSlot(int slot) {
        return blockedSlots.contains(slot);
    }

    @Override
    public @NotNull Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("AddMaterialMenuHolder inventory was not initialized");
        }
        return inventory;
    }
}
