package dev.letrongphuoc.ihopper.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final Pattern RAW_HEX_PATTERN = Pattern.compile("(?i)(?<!&)#([A-F0-9]{6})");
    private static final LegacyComponentSerializer AMPERSAND_SERIALIZER = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();
    private static final PlainTextComponentSerializer PLAIN_SERIALIZER = PlainTextComponentSerializer.plainText();

    private TextUtil() {
    }

    public static String replacePlaceholders(String text, Map<String, String> placeholders) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        String output = text;
        if (placeholders != null && !placeholders.isEmpty()) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                String key = "{" + entry.getKey() + "}";
                String value = entry.getValue() == null ? "" : entry.getValue();
                output = output.replace(key, value);
            }
        }
        return output;
    }

    public static Component component(String text) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        return AMPERSAND_SERIALIZER.deserialize(normalizeHex(text))
                .decoration(TextDecoration.ITALIC, false);
    }

    public static Component component(
            String text,
            Map<String, String> placeholders,
            Map<String, Component> componentPlaceholders
    ) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }

        String withTokens = text;
        Map<String, Component> tokenReplacements = new LinkedHashMap<>();
        if (componentPlaceholders != null && !componentPlaceholders.isEmpty()) {
            int tokenIndex = 0;
            for (Map.Entry<String, Component> entry : componentPlaceholders.entrySet()) {
                String key = entry.getKey();
                if (key == null || key.isEmpty()) {
                    continue;
                }

                String placeholder = "{" + key + "}";
                if (!withTokens.contains(placeholder)) {
                    continue;
                }

                String token = "{__sw_component_" + tokenIndex++ + "__}";
                withTokens = withTokens.replace(placeholder, token);
                Component value = entry.getValue() == null ? Component.empty() : entry.getValue();
                tokenReplacements.put(token, value.decoration(TextDecoration.ITALIC, false));
            }
        }

        String replaced = replacePlaceholders(withTokens, placeholders);
        Component output = AMPERSAND_SERIALIZER.deserialize(normalizeHex(replaced))
                .decoration(TextDecoration.ITALIC, false);
        if (tokenReplacements.isEmpty()) {
            return output;
        }

        for (Map.Entry<String, Component> replacement : tokenReplacements.entrySet()) {
            output = output.replaceText(TextReplacementConfig.builder()
                    .matchLiteral(replacement.getKey())
                    .replacement(replacement.getValue())
                    .build());
        }
        return output.decoration(TextDecoration.ITALIC, false);
    }

    public static List<Component> componentList(
            List<String> list,
            Map<String, String> placeholders,
            Map<String, Component> componentPlaceholders
    ) {
        List<Component> result = new ArrayList<>();
        if (list == null || list.isEmpty()) {
            return result;
        }

        for (String line : list) {
            result.add(component(line, placeholders, componentPlaceholders));
        }
        return result;
    }

    public static String plain(String text) {
        return PLAIN_SERIALIZER.serialize(component(text));
    }

    private static String normalizeHex(String text) {
        return RAW_HEX_PATTERN.matcher(text).replaceAll("&#$1");
    }
}
