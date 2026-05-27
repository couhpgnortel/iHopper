package dev.letrongphuoc.ihopper.config;

import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;

public record MineralDefinition(
        String key,
        Material material,
        String displayName,
        double sellPrice,
        long maxStorage
) {
    public boolean hasCustomDisplayName() {
        return displayName != null && !displayName.isBlank();
    }

    public @NotNull String customDisplayNameOrEmpty() {
        return hasCustomDisplayName() ? displayName : "";
    }
}
