package dev.letrongphuoc.ihopper.command;

import dev.letrongphuoc.ihopper.iHopper;
import dev.letrongphuoc.ihopper.config.MineralDefinition;
import dev.letrongphuoc.ihopper.util.AutoSmeltUtil;
import dev.letrongphuoc.ihopper.util.ExplosionUtil;
import dev.letrongphuoc.ihopper.util.MineralNameUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class IHopperCommand implements CommandExecutor, TabCompleter {

    private final iHopper plugin;

    public IHopperCommand(iHopper plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        String subCommand = args.length == 0 ? "open" : args[0].toLowerCase(Locale.ROOT);
        switch (subCommand) {
            case "autosmelt" -> {
                handleAutoSmeltCommand(sender);
                return true;
            }
            case "explosion" -> {
                handleExplosionCommand(sender, args);
                return true;
            }
            case "open" -> {
                if (!sender.hasPermission("ihopper.use") && !sender.hasPermission("ihopper.admin")) {
                    plugin.getConfigManager().send(sender, "errors.no-use-permission");
                    return true;
                }
                openForPlayer(sender);
                return true;
            }
            case "reload" -> {
                if (!sender.hasPermission("ihopper.admin")) {
                    plugin.getConfigManager().send(sender, "errors.no-permission");
                    return true;
                }
                plugin.reloadPlugin();
                plugin.getConfigManager().send(sender, "system.reload-success");
                return true;
            }
            case "upgrade" -> {
                if (!sender.hasPermission("ihopper.admin")) {
                    plugin.getConfigManager().send(sender, "errors.no-permission");
                    return true;
                }
                handleUpgradeCommand(sender, args);
                return true;
            }
            default -> {
                plugin.getConfigManager().send(sender, "errors.unknown-subcommand");
                return true;
            }
        }
    }

    @Override
    public @NotNull List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String alias,
            @NotNull String[] args
    ) {
        if (args.length == 1) {
            return tabCompleteRoot(sender, args[0]);
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("explosion")) {
            if (!sender.hasPermission("ihopper.explosion")) {
                return Collections.emptyList();
            }
            String input = args[1].toLowerCase(Locale.ROOT);
            List<String> suggestions = new ArrayList<>();
            for (int level : ExplosionUtil.getConfiguredLevels(plugin)) {
                String value = String.valueOf(level);
                if (value.startsWith(input)) {
                    suggestions.add(value);
                }
            }
            return suggestions;
        }
        if (!sender.hasPermission("ihopper.admin")) {
            return Collections.emptyList();
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("upgrade")) {
            String input = args[1].toLowerCase(Locale.ROOT);
            List<String> suggestions = new ArrayList<>();
            if ("vatlieu".startsWith(input)) {
                suggestions.add("vatlieu");
            }
            if ("spacelimit".startsWith(input)) {
                suggestions.add("spacelimit");
            }
            return suggestions;
        }

        if (args.length >= 3 && args[0].equalsIgnoreCase("upgrade")) {
            String upgradeType = args[1].toLowerCase(Locale.ROOT);
            if (upgradeType.equals("vatlieu")) {
                return tabCompleteVatLieu(args);
            }
            if (upgradeType.equals("spacelimit")) {
                return tabCompleteSpaceLimit(args);
            }
        }

        return Collections.emptyList();
    }

    private @NotNull List<String> tabCompleteRoot(@NotNull CommandSender sender, @NotNull String rawInput) {
        String input = rawInput.toLowerCase(Locale.ROOT);
        List<String> suggestions = new ArrayList<>();
        if ((sender.hasPermission("ihopper.use") || sender.hasPermission("ihopper.admin"))
                && "open".startsWith(input)) {
            suggestions.add("open");
        }
        if (sender.hasPermission("ihopper.autosmelt") && "autosmelt".startsWith(input)) {
            suggestions.add("autosmelt");
        }
        if (sender.hasPermission("ihopper.explosion") && "explosion".startsWith(input)) {
            suggestions.add("explosion");
        }
        if (sender.hasPermission("ihopper.admin") && "reload".startsWith(input)) {
            suggestions.add("reload");
        }
        if (sender.hasPermission("ihopper.admin") && "upgrade".startsWith(input)) {
            suggestions.add("upgrade");
        }
        return suggestions;
    }

    private @NotNull List<String> tabCompleteVatLieu(@NotNull String[] args) {
        if (args.length == 3) {
            String input = args[2].toLowerCase(Locale.ROOT);
            List<String> suggestions = suggestOnlinePlayersOrAll(input);
            String stepText = String.valueOf(plugin.getConfigManager().getAddMaterialUpgradeStep());
            if (stepText.startsWith(input)) {
                suggestions.add(stepText);
            }
            return suggestions;
        }

        if (args.length == 4) {
            String input = args[3].toLowerCase(Locale.ROOT);
            if (isPositiveInteger(args[2])) {
                return suggestOnlinePlayersOrAll(input);
            }

            String stepText = String.valueOf(plugin.getConfigManager().getAddMaterialUpgradeStep());
            if (stepText.startsWith(input)) {
                return List.of(stepText);
            }
        }
        return Collections.emptyList();
    }

    private @NotNull List<String> tabCompleteSpaceLimit(@NotNull String[] args) {
        if (args.length == 3) {
            String input = args[2].toLowerCase(Locale.ROOT);
            List<String> suggestions = new ArrayList<>();
            if ("all".startsWith(input)) {
                suggestions.add("all");
            }
            for (MineralDefinition mineral : plugin.getConfigManager().getMinerals()) {
                String key = mineral.key();
                if (key.toLowerCase(Locale.ROOT).startsWith(input)) {
                    suggestions.add(key);
                }
            }
            return suggestions;
        }

        if (args.length == 4) {
            String input = args[3].toLowerCase(Locale.ROOT);
            List<String> suggestions = suggestOnlinePlayersOrAll(input);
            String stepText = String.valueOf(plugin.getConfigManager().getSpaceLimitUpgradeStep());
            if (stepText.startsWith(input)) {
                suggestions.add(stepText);
            }
            return suggestions;
        }

        if (args.length == 5) {
            String input = args[4].toLowerCase(Locale.ROOT);
            if (isPositiveInteger(args[3])) {
                return suggestOnlinePlayersOrAll(input);
            }

            String stepText = String.valueOf(plugin.getConfigManager().getSpaceLimitUpgradeStep());
            if (stepText.startsWith(input)) {
                return List.of(stepText);
            }
        }
        return Collections.emptyList();
    }

    private @NotNull List<String> suggestOnlinePlayersOrAll(@NotNull String input) {
        List<String> suggestions = new ArrayList<>();
        if ("all".startsWith(input)) {
            suggestions.add("all");
        }
        suggestions.addAll(suggestOnlinePlayers(input));
        return suggestions;
    }

    private @NotNull List<String> suggestOnlinePlayers(@NotNull String input) {
        List<String> suggestions = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            String name = online.getName();
            if (name.toLowerCase(Locale.ROOT).startsWith(input)) {
                suggestions.add(name);
            }
        }
        return suggestions;
    }

    private void openForPlayer(@NotNull CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.getConfigManager().send(sender, "errors.player-only");
            return;
        }

        plugin.getGuiManager().openMain(player);
    }

    private void handleAutoSmeltCommand(@NotNull CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.getConfigManager().send(sender, "errors.player-only");
            return;
        }
        if (!player.hasPermission("ihopper.autosmelt")) {
            plugin.getConfigManager().send(player, "errors.no-permission");
            return;
        }

        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir()) {
            plugin.getConfigManager().send(player, "errors.autosmelt-hold-tool");
            return;
        }
        if (isUnsupportedMiningTool(item.getType())) {
            plugin.getConfigManager().send(player, "errors.autosmelt-invalid-tool");
            return;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            plugin.getConfigManager().send(player, "errors.autosmelt-invalid-tool");
            return;
        }

        boolean active = AutoSmeltUtil.hasAutoSmeltTag(plugin, meta) || AutoSmeltUtil.hasAutoSmeltLore(plugin, meta);
        if (active) {
            boolean pluginGlow = AutoSmeltUtil.hasGlowAddedTag(plugin, meta);
            AutoSmeltUtil.setAutoSmeltTag(plugin, meta, false);
            AutoSmeltUtil.setGlowAddedTag(plugin, meta, false);
            AutoSmeltUtil.removeConfiguredLore(plugin, meta);

            if (pluginGlow) {
                meta.removeEnchant(Enchantment.UNBREAKING);
                meta.removeItemFlags(ItemFlag.HIDE_ENCHANTS);
            }

            item.setItemMeta(meta);
            player.getInventory().setItemInMainHand(item);
            plugin.getConfigManager().send(player, "events.autosmelt-removed");
            return;
        }

        AutoSmeltUtil.setAutoSmeltTag(plugin, meta, true);
        AutoSmeltUtil.removeConfiguredLore(plugin, meta);
        AutoSmeltUtil.appendConfiguredLore(plugin, meta);

        boolean glow = plugin.getConfigManager().getMainConfig().getBoolean("settings.autosmelt.glow", true);
        boolean glowAdded = false;
        if (glow) {
            if (!meta.hasEnchants()) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                glowAdded = true;
            }
        }
        AutoSmeltUtil.setGlowAddedTag(plugin, meta, glowAdded);

        item.setItemMeta(meta);
        player.getInventory().setItemInMainHand(item);
        plugin.getConfigManager().send(player, "events.autosmelt-applied");
    }

    private void handleExplosionCommand(@NotNull CommandSender sender, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getConfigManager().send(sender, "errors.player-only");
            return;
        }
        if (!player.hasPermission("ihopper.explosion")) {
            plugin.getConfigManager().send(player, "errors.no-permission");
            return;
        }
        if (args.length < 2) {
            plugin.getConfigManager().send(player, "system.explosion-usage");
            return;
        }

        int level;
        try {
            level = Integer.parseInt(args[1]);
        } catch (NumberFormatException ex) {
            plugin.getConfigManager().send(player, "errors.explosion-invalid-level", Map.of(
                    "levels", formattedExplosionLevels()
            ));
            return;
        }

        if (level <= 0 || !ExplosionUtil.hasConfiguredLevel(plugin, level)) {
            plugin.getConfigManager().send(player, "errors.explosion-invalid-level", Map.of(
                    "levels", formattedExplosionLevels()
            ));
            return;
        }

        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir()) {
            plugin.getConfigManager().send(player, "errors.autosmelt-hold-tool");
            return;
        }
        if (isUnsupportedMiningTool(item.getType())) {
            plugin.getConfigManager().send(player, "errors.explosion-invalid-tool");
            return;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            plugin.getConfigManager().send(player, "errors.explosion-invalid-tool");
            return;
        }

        int oldLevel = ExplosionUtil.getExplosionLevel(plugin, meta);
        if (oldLevel == level) {
            ExplosionUtil.setExplosionLevelTag(plugin, meta, 0);
            ExplosionUtil.removeConfiguredLore(plugin, meta);

            item.setItemMeta(meta);
            player.getInventory().setItemInMainHand(item);
            plugin.getConfigManager().send(player, "events.explosion-removed", Map.of(
                    "level", String.valueOf(level)
            ));
            return;
        }

        ExplosionUtil.setExplosionLevelTag(plugin, meta, level);
        ExplosionUtil.removeConfiguredLore(plugin, meta);
        ExplosionUtil.appendConfiguredLore(plugin, meta, level);

        item.setItemMeta(meta);
        player.getInventory().setItemInMainHand(item);
        plugin.getConfigManager().send(player, "events.explosion-applied", Map.of(
                "level", String.valueOf(level)
        ));
    }

    private @NotNull String formattedExplosionLevels() {
        List<Integer> levels = ExplosionUtil.getConfiguredLevels(plugin);
        if (levels.isEmpty()) {
            return "none";
        }

        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < levels.size(); i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(levels.get(i));
        }
        return builder.toString();
    }

    private boolean isUnsupportedMiningTool(@NotNull Material material) {
        return !material.name().endsWith("_PICKAXE");
    }

    private void handleUpgradeCommand(@NotNull CommandSender sender, @NotNull String[] args) {
        if (args.length < 2) {
            plugin.getConfigManager().send(sender, "system.upgrade-usage");
            return;
        }

        String upgradeType = args[1].toLowerCase(Locale.ROOT);
        switch (upgradeType) {
            case "vatlieu" -> handleVatLieuUpgrade(sender, args);
            case "spacelimit" -> handleSpaceLimitUpgrade(sender, args);
            default -> plugin.getConfigManager().send(sender, "system.upgrade-usage");
        }
    }

    private void handleVatLieuUpgrade(@NotNull CommandSender sender, @NotNull String[] args) {
        List<Player> targets = resolveUpgradeTargets(sender, args, 2, "system.upgrade-usage");
        if (targets == null) {
            return;
        }

        Integer parsedAmount = resolveUpgradeAmount(args, 2);
        if (parsedAmount == null) {
            plugin.getConfigManager().send(sender, "system.upgrade-usage");
            return;
        }
        int amount = parsedAmount;

        if (amount <= 0) {
            plugin.getConfigManager().send(sender, "errors.invalid-number", Map.of(
                    "value", String.valueOf(amount)
            ));
            return;
        }

        for (Player target : targets) {
            applyVatLieuUpgrade(sender, target, amount);
        }
    }

    private void applyVatLieuUpgrade(@NotNull CommandSender sender, @NotNull Player target, int amount) {
        int oldLimit = plugin.getStorageManager().getAddMaterialLimit(target.getUniqueId());
        if (oldLimit < 0) {
            plugin.getConfigManager().send(sender, "system.upgrade-unlimited", Map.of(
                    "player", target.getName()
            ));
            return;
        }

        int maxLimit = plugin.getConfigManager().getAddMaterialMaxLimit();
        if (maxLimit >= 0 && oldLimit >= maxLimit) {
            plugin.getConfigManager().send(sender, "system.upgrade-max-reached", Map.of(
                    "player", target.getName(),
                    "limit", plugin.getConfigManager().formatNumber(maxLimit),
                    "limit_raw", String.valueOf(maxLimit)
            ));
            return;
        }

        int updated = plugin.getStorageManager().upgradeAddMaterialLimit(target.getUniqueId(), amount);
        int increased = Math.max(0, updated - oldLimit);
        if (increased == 0) {
            plugin.getConfigManager().send(sender, "system.upgrade-max-reached", Map.of(
                    "player", target.getName(),
                    "limit", plugin.getConfigManager().formatNumber(updated),
                    "limit_raw", String.valueOf(updated)
            ));
            return;
        }

        String oldText = plugin.getConfigManager().formatNumber(oldLimit);
        String newText = plugin.getConfigManager().formatNumber(updated);
        plugin.getConfigManager().send(sender, "system.upgrade-success", Map.of(
                "player", target.getName(),
                "amount", plugin.getConfigManager().formatNumber(increased),
                "amount_raw", String.valueOf(increased),
                "old_limit", oldText,
                "old_limit_raw", String.valueOf(oldLimit),
                "new_limit", newText,
                "new_limit_raw", String.valueOf(updated)
        ));

        if (!sender.getName().equals(target.getName())) {
            plugin.getConfigManager().send(target, "system.upgrade-notify", Map.of(
                    "player", sender.getName(),
                    "amount", plugin.getConfigManager().formatNumber(increased),
                    "amount_raw", String.valueOf(increased),
                    "new_limit", newText,
                    "new_limit_raw", String.valueOf(updated)
            ));
        }
    }

    private void handleSpaceLimitUpgrade(@NotNull CommandSender sender, @NotNull String[] args) {
        if (args.length < 3) {
            plugin.getConfigManager().send(sender, "system.spacelimit-usage");
            return;
        }

        List<MineralDefinition> minerals = resolveMineralsForUpgrade(args[2]);
        if (minerals.isEmpty()) {
            plugin.getConfigManager().send(sender, "errors.mineral-not-found");
            return;
        }

        List<Player> targets = resolveUpgradeTargets(sender, args, 3, "system.spacelimit-usage");
        if (targets == null) {
            return;
        }

        Integer parsedAmount = resolveUpgradeAmount(args, 3);
        if (parsedAmount == null) {
            plugin.getConfigManager().send(sender, "system.spacelimit-usage");
            return;
        }
        int amount = parsedAmount;

        if (amount <= 0) {
            plugin.getConfigManager().send(sender, "errors.invalid-number", Map.of(
                    "value", String.valueOf(amount)
            ));
            return;
        }

        for (Player target : targets) {
            for (MineralDefinition mineral : minerals) {
                applySpaceLimitUpgrade(sender, target, mineral, amount);
            }
        }
    }

    private void applySpaceLimitUpgrade(
            @NotNull CommandSender sender,
            @NotNull Player target,
            @NotNull MineralDefinition mineral,
            int amount
    ) {
        long oldLimit = plugin.getStorageManager().getMaterialStorageLimit(target.getUniqueId(), mineral.key());
        if (oldLimit < 0L) {
            plugin.getConfigManager().send(sender, "system.spacelimit-unlimited", Map.of(
                    "player", target.getName(),
                    "mineral", mineral.key(),
                    "mineral_plain", MineralNameUtil.resolvePlainName(mineral)
            ));
            return;
        }

        int maxLimit = plugin.getConfigManager().getSpaceLimitUpgradeMaxLimit();
        if (maxLimit >= 0 && oldLimit >= maxLimit) {
            plugin.getConfigManager().send(sender, "system.spacelimit-max-reached", Map.of(
                    "player", target.getName(),
                    "mineral", mineral.key(),
                    "mineral_plain", MineralNameUtil.resolvePlainName(mineral),
                    "limit", plugin.getConfigManager().formatNumber(maxLimit),
                    "limit_raw", String.valueOf(maxLimit)
            ));
            return;
        }

        long updated = plugin.getStorageManager().upgradeMaterialStorageLimit(target.getUniqueId(), mineral.key(), amount);
        long increased = Math.max(0L, updated - oldLimit);
        if (increased == 0L) {
            plugin.getConfigManager().send(sender, "system.spacelimit-max-reached", Map.of(
                    "player", target.getName(),
                    "mineral", mineral.key(),
                    "mineral_plain", MineralNameUtil.resolvePlainName(mineral),
                    "limit", plugin.getConfigManager().formatNumber(updated),
                    "limit_raw", String.valueOf(updated)
            ));
            return;
        }

        String oldText = plugin.getConfigManager().formatNumber(oldLimit);
        String newText = plugin.getConfigManager().formatNumber(updated);
        Map<String, String> placeholders = Map.of(
                "player", target.getName(),
                "mineral", mineral.key(),
                "mineral_plain", MineralNameUtil.resolvePlainName(mineral),
                "amount", plugin.getConfigManager().formatNumber(increased),
                "amount_raw", String.valueOf(increased),
                "old_limit", oldText,
                "old_limit_raw", String.valueOf(oldLimit),
                "new_limit", newText,
                "new_limit_raw", String.valueOf(updated)
        );

        plugin.getConfigManager().send(sender, "system.spacelimit-success", placeholders);
        if (!sender.getName().equals(target.getName())) {
            plugin.getConfigManager().send(target, "system.spacelimit-notify", placeholders);
        }
    }

    private @Nullable Integer resolveUpgradeAmount(@NotNull String[] args, int startIndex) {
        Integer amount = null;
        for (int i = startIndex; i < args.length; i++) {
            String token = args[i];
            if (!isPositiveInteger(token)) {
                continue;
            }
            if (amount != null) {
                return null;
            }
            amount = Integer.parseInt(token);
        }

        return amount == null ? defaultUpgradeAmount(startIndex) : amount;
    }

    private @NotNull Integer defaultUpgradeAmount(int startIndex) {
        if (startIndex == 2) {
            return plugin.getConfigManager().getAddMaterialUpgradeStep();
        }
        return plugin.getConfigManager().getSpaceLimitUpgradeStep();
    }

    private @Nullable List<Player> resolveUpgradeTargets(
            @NotNull CommandSender sender,
            @NotNull String[] args,
            int startIndex,
            @NotNull String usagePath
    ) {
        if (args.length > startIndex + 2) {
            plugin.getConfigManager().send(sender, usagePath);
            return null;
        }

        String playerToken = null;
        for (int i = startIndex; i < args.length; i++) {
            String token = args[i];
            if (isPositiveInteger(token)) {
                continue;
            }
            if (playerToken != null) {
                plugin.getConfigManager().send(sender, usagePath);
                return null;
            }
            playerToken = token;
        }

        if (playerToken == null) {
            if (sender instanceof Player player) {
                return List.of(player);
            }
            plugin.getConfigManager().send(sender, usagePath);
            return null;
        }
        return resolvePlayerTargets(sender, playerToken);
    }

    private @Nullable List<Player> resolvePlayerTargets(@NotNull CommandSender sender, @NotNull String token) {
        if (token.equalsIgnoreCase("all")) {
            List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
            if (players.isEmpty()) {
                plugin.getConfigManager().send(sender, "errors.player-not-found", Map.of(
                        "player", token
                ));
                return null;
            }
            return players;
        }

        Player target = Bukkit.getPlayerExact(token);
        if (target == null) {
            plugin.getConfigManager().send(sender, "errors.player-not-found", Map.of(
                    "player", token
            ));
            return null;
        }
        return List.of(target);
    }

    private @NotNull List<MineralDefinition> resolveMineralsForUpgrade(@NotNull String token) {
        if (token.equalsIgnoreCase("all")) {
            return new ArrayList<>(plugin.getConfigManager().getMinerals());
        }
        MineralDefinition mineral = resolveMineral(token);
        if (mineral == null) {
            return Collections.emptyList();
        }
        return List.of(mineral);
    }

    private MineralDefinition resolveMineral(@NotNull String input) {
        MineralDefinition byKey = plugin.getConfigManager().getMineral(input);
        if (byKey != null) {
            return byKey;
        }

        Material material = Material.matchMaterial(input.toUpperCase(Locale.ROOT));
        if (material == null) {
            return null;
        }
        return plugin.getConfigManager().getMineralByMaterial(material);
    }

    private boolean isPositiveInteger(@NotNull String value) {
        try {
            return Integer.parseInt(value) > 0;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }
}
