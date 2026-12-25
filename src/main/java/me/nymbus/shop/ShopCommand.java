package me.nymbus.shop;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ShopCommand implements TabExecutor {

    private final Main plugin;

    public ShopCommand(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String[] args) {
        ConfigManager cfg = plugin.configManager();

        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("nymbusshop.admin")) {
                cfg.send(sender, "no-permission", "&cНет прав.");
                return true;
            }
            if (cfg.load()) {
                plugin.closeShopInventories();
                cfg.send(sender, "reloaded", "&aКонфиг перезагружен.");
            } else {
                cfg.send(sender, "reload-failed", "&cОшибка в config.yml, смотрите консоль.");
            }
            return true;
        }

        if (!(sender instanceof Player player)) {
            cfg.send(sender, "players-only", "&cКоманда только для игроков.");
            return true;
        }
        if (!player.hasPermission("nymbusshop.use")) {
            cfg.send(player, "no-permission", "&cНет прав.");
            return true;
        }

        if (args.length == 0) {
            plugin.shopGUI().openMain(player);
            return true;
        }

        ConfigManager.Category category = args.length == 1 ? cfg.category(args[0]) : null;
        if (category == null) {
            cfg.send(player, "unknown-category", "&cКатегории: &f%list%",
                    "%list%", String.join(", ", cfg.categories().keySet()));
            return true;
        }
        plugin.shopGUI().openCategory(player, category);
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> options = new ArrayList<>(plugin.configManager().categories().keySet());
        if (sender.hasPermission("nymbusshop.admin")) {
            options.add("reload");
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.startsWith(prefix));
        return options;
    }
}
