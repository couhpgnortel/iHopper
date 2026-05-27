package dev.letrongphuoc.ihopper.util;

import dev.letrongphuoc.ihopper.config.MineralDefinition;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

public final class MineralNameUtil {

    private MineralNameUtil() {
    }

    public static @NotNull String resolvePlainName(@NotNull MineralDefinition mineral) {
        if (mineral.hasCustomDisplayName()) {
            return TextUtil.plain(mineral.displayName());
        }

        String key = mineral.material().translationKey();
        int index = key.lastIndexOf('.');
        String rawName = index >= 0
                ? key.substring(index + 1)
                : mineral.material().name().toLowerCase(Locale.ROOT);

        StringBuilder builder = new StringBuilder(rawName.length());
        for (String word : rawName.split("_")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            builder.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                builder.append(word.substring(1));
            }
        }
        return builder.isEmpty() ? rawName : builder.toString();
    }

    public static @NotNull Component resolvePlainComponent(@NotNull MineralDefinition mineral) {
        if (mineral.hasCustomDisplayName()) {
            return Component.text(TextUtil.plain(mineral.displayName()))
                    .decoration(TextDecoration.ITALIC, false);
        }
        return Component.translatable(mineral.material().translationKey())
                .decoration(TextDecoration.ITALIC, false);
    }
}
