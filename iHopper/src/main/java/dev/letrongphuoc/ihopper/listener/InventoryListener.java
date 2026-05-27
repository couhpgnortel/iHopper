package dev.letrongphuoc.ihopper.listener;

import dev.letrongphuoc.ihopper.iHopper;
import dev.letrongphuoc.ihopper.gui.menu.AddMaterialMenuHolder;
import dev.letrongphuoc.ihopper.gui.menu.ActionMenuHolder;
import dev.letrongphuoc.ihopper.gui.menu.MainMenuHolder;
import dev.letrongphuoc.ihopper.gui.menu.HopperSettingsMenuHolder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class InventoryListener implements Listener {

    private final iHopper plugin;

    public InventoryListener(iHopper plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        Inventory topInventory = event.getView().getTopInventory();
        InventoryHolder holder = topInventory.getHolder();

        if (holder instanceof MainMenuHolder mainHolder) {
            event.setCancelled(true);
            if (event.getClickedInventory() != topInventory) {
                return;
            }
            plugin.getGuiManager().handleMainClick(player, mainHolder, event.getRawSlot(), event.getClick());
            return;
        }

        if (holder instanceof ActionMenuHolder actionHolder) {
            event.setCancelled(true);
            if (event.getClickedInventory() != topInventory) {
                return;
            }
            plugin.getGuiManager().handleActionClick(player, actionHolder, event.getRawSlot());
            return;
        }

        if (holder instanceof HopperSettingsMenuHolder settingsHolder) {
            event.setCancelled(true);
            if (event.getClickedInventory() != topInventory) {
                return;
            }
            plugin.getGuiManager().handleSettingsClick(player, settingsHolder, event.getRawSlot());
            return;
        }

        if (holder instanceof AddMaterialMenuHolder addMaterialHolder) {
            int rawSlot = event.getRawSlot();
            int topSize = topInventory.getSize();

            if (rawSlot >= 0 && rawSlot < topSize && addMaterialHolder.isBlockedSlot(rawSlot)) {
                event.setCancelled(true);
                return;
            }

            ItemStack cursor = event.getCursor();
            if (rawSlot >= 0 && rawSlot < topSize
                    && cursor.getType() != org.bukkit.Material.AIR
            ) {
                if (plugin.getGuiManager().shouldBlockAddMaterialToMenu(player, topInventory, cursor, true)) {
                    event.setCancelled(true);
                    return;
                }
            }

            if (event.isShiftClick() && event.getClickedInventory() != topInventory) {
                ItemStack current = event.getCurrentItem();
                if (current != null
                        && current.getType() != org.bukkit.Material.AIR) {
                    if (plugin.getGuiManager().shouldBlockAddMaterialToMenu(player, topInventory, current, true)) {
                        event.setCancelled(true);
                    }
                }
            }

            if (rawSlot >= 0 && rawSlot < topSize && event.getClick() == ClickType.NUMBER_KEY) {
                int hotbarSlot = event.getHotbarButton();
                if (hotbarSlot >= 0) {
                    ItemStack hotbarItem = player.getInventory().getItem(hotbarSlot);
                    if (hotbarItem != null
                            && hotbarItem.getType() != org.bukkit.Material.AIR
                            && plugin.getGuiManager().shouldBlockAddMaterialToMenu(
                            player,
                            topInventory,
                            hotbarItem,
                            true
                    )) {
                        event.setCancelled(true);
                    }
                }
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof MainMenuHolder
                || holder instanceof ActionMenuHolder
                || holder instanceof HopperSettingsMenuHolder) {
            event.setCancelled(true);
            return;
        }

        if (holder instanceof AddMaterialMenuHolder addMaterialHolder) {
            int topSize = event.getView().getTopInventory().getSize();
            for (int rawSlot : event.getRawSlots()) {
                if (rawSlot < 0 || rawSlot >= topSize) {
                    continue;
                }
                if (addMaterialHolder.isBlockedSlot(rawSlot)) {
                    event.setCancelled(true);
                    return;
                }
            }

            ItemStack oldCursor = event.getOldCursor();
            if (oldCursor.getType() != org.bukkit.Material.AIR
                    && event.getWhoClicked() instanceof Player player
                    && plugin.getGuiManager().shouldBlockAddMaterialToMenu(
                    player,
                    event.getView().getTopInventory(),
                    oldCursor,
                    true
            )) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }

        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof AddMaterialMenuHolder addMaterialHolder) {
            plugin.getGuiManager().handleAddMaterialClose(player, addMaterialHolder, event.getInventory());
        }
    }
}
