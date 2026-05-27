package dev.letrongphuoc.ihopper.util;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class SlotParser {

    private SlotParser() {
    }

    public static Set<Integer> parseSlots(Object raw, int inventorySize) {
        Set<Integer> slots = new LinkedHashSet<>();
        switch (raw) {
            case null -> {
                return slots;
            }
            case Number number -> addSlot(number.intValue(), inventorySize, slots);
            case String string -> parseCsv(string, inventorySize, slots);
            case List<?> list -> {
                for (Object entry : list) {
                    if (entry == null) {
                        continue;
                    }
                    if (entry instanceof Number number) {
                        addSlot(number.intValue(), inventorySize, slots);
                    } else {
                        parseCsv(entry.toString(), inventorySize, slots);
                    }
                }
            }
            default -> {
            }
        }

        return slots;
    }

    private static void parseCsv(String csv, int inventorySize, Set<Integer> slots) {
        if (csv == null || csv.isEmpty()) {
            return;
        }
        String[] parts = csv.split(",");
        for (String rawPart : parts) {
            parsePart(rawPart.trim(), inventorySize, slots);
        }
    }

    private static void parsePart(String part, int inventorySize, Set<Integer> slots) {
        if (part.isEmpty()) {
            return;
        }

        if (part.contains("-")) {
            String[] range = part.split("-", 2);
            if (range.length != 2) {
                return;
            }

            Integer start = parseInt(range[0].trim());
            Integer end = parseInt(range[1].trim());
            if (start == null || end == null) {
                return;
            }

            if (start > end) {
                int temp = start;
                start = end;
                end = temp;
            }

            for (int slot = start; slot <= end; slot++) {
                addSlot(slot, inventorySize, slots);
            }
            return;
        }

        Integer slot = parseInt(part);
        if (slot != null) {
            addSlot(slot, inventorySize, slots);
        }
    }

    private static Integer parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static void addSlot(int slot, int inventorySize, Set<Integer> slots) {
        if (slot >= 0 && slot < inventorySize) {
            slots.add(slot);
        }
    }
}
