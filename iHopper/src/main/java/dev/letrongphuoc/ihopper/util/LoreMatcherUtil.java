package dev.letrongphuoc.ihopper.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class LoreMatcherUtil {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");
    private static final Pattern SYMBOL_OR_PUNCT = Pattern.compile("[\\p{S}\\p{Punct}]");

    private LoreMatcherUtil() {
    }

    public static @NotNull List<String> normalizeConfiguredLines(@NotNull List<String> lines) {
        List<String> output = new ArrayList<>(lines.size());
        for (String line : lines) {
            output.add(normalizePlain(TextUtil.plain(line)));
        }
        return output;
    }

    public static @NotNull List<String> normalizeComponentLines(@NotNull List<Component> lines) {
        List<String> output = new ArrayList<>(lines.size());
        for (Component line : lines) {
            output.add(normalizePlain(PLAIN.serialize(line)));
        }
        return output;
    }

    public static @NotNull DetectionTargets buildDetectionTargets(@NotNull List<String> normalizedLines) {
        List<String> exactTargets = new ArrayList<>();
        List<String> relaxedTargets = new ArrayList<>();
        for (String line : normalizedLines) {
            if (line.isEmpty()) {
                continue;
            }
            exactTargets.add(line);
            String relaxed = normalizeRelaxed(line);
            if (!relaxed.isEmpty()) {
                relaxedTargets.add(relaxed);
            }
        }
        return new DetectionTargets(exactTargets, relaxedTargets);
    }

    public static boolean containsAnyLine(@NotNull List<Component> lore, @NotNull DetectionTargets targets) {
        if (targets.isEmpty()) {
            return false;
        }

        for (Component line : lore) {
            String plain = normalizePlain(PLAIN.serialize(line));
            if (matchesNormalizedLine(plain, targets)) {
                return true;
            }
        }
        return false;
    }

    public static void removeMatchingLines(@NotNull List<Component> lines, @NotNull DetectionTargets targets) {
        if (targets.isEmpty()) {
            return;
        }

        for (int i = lines.size() - 1; i >= 0; i--) {
            String plain = normalizePlain(PLAIN.serialize(lines.get(i)));
            if (matchesNormalizedLine(plain, targets)) {
                lines.remove(i);
            }
        }
    }

    public static void appendConfiguredLore(@NotNull ItemMeta meta, @NotNull List<String> configuredLore) {
        List<Component> current = meta.lore();
        List<Component> updated = current == null ? new ArrayList<>() : new ArrayList<>(current);
        updated.addAll(TextUtil.componentList(configuredLore, java.util.Map.of(), java.util.Map.of()));
        meta.lore(updated);
    }

    public static boolean removeRepeatedBlock(
            @NotNull List<Component> updated,
            @NotNull List<String> currentPlain,
            @NotNull List<String> block
    ) {
        int index = indexOfSubList(currentPlain, block);
        boolean removed = false;
        while (index >= 0) {
            removed = true;
            for (int i = 0; i < block.size() && index < updated.size(); i++) {
                updated.remove(index);
                currentPlain.remove(index);
            }
            index = indexOfSubList(currentPlain, block);
        }
        return removed;
    }

    public static int indexOfSubList(@NotNull List<String> source, @NotNull List<String> target) {
        if (target.isEmpty() || source.size() < target.size()) {
            return -1;
        }

        for (int i = 0; i <= source.size() - target.size(); i++) {
            boolean matched = true;
            for (int j = 0; j < target.size(); j++) {
                if (!source.get(i + j).equals(target.get(j))) {
                    matched = false;
                    break;
                }
            }
            if (matched) {
                return i;
            }
        }
        return -1;
    }

    public static @NotNull String normalizePlain(@NotNull String input) {
        String cleaned = input.replace('\u00A0', ' ').trim().toLowerCase(Locale.ROOT);
        return MULTI_SPACE.matcher(cleaned).replaceAll(" ");
    }

    public static @NotNull String normalizeRelaxed(@NotNull String input) {
        String normalized = normalizePlain(input);
        String stripped = SYMBOL_OR_PUNCT.matcher(normalized).replaceAll(" ");
        return MULTI_SPACE.matcher(stripped).replaceAll(" ").trim();
    }

    private static boolean matchesNormalizedLine(@NotNull String plain, @NotNull DetectionTargets targets) {
        if (matchesAny(plain, targets.exact())) {
            return true;
        }
        String relaxed = normalizeRelaxed(plain);
        return !relaxed.isEmpty() && matchesAny(relaxed, targets.relaxed());
    }

    private static boolean matchesAny(@NotNull String input, @NotNull List<String> targets) {
        if (input.isEmpty()) {
            return false;
        }
        for (String target : targets) {
            if (target.isEmpty()) {
                continue;
            }
            if (input.equals(target) || input.contains(target)) {
                return true;
            }
        }
        return false;
    }

    public record DetectionTargets(List<String> exact, List<String> relaxed) {
        public boolean isEmpty() {
            return exact.isEmpty() && relaxed.isEmpty();
        }
    }
}
