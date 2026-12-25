package me.nymbus.shop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

public final class ConfigManager {

    public record ShopItem(Material material, double price) {
    }

    public record Category(String id, String title, Material icon, List<ShopItem> items) {
    }

    private final Main plugin;
    private YamlConfiguration config = new YamlConfiguration();
    private Map<String, Category> categories = Map.of();

    public ConfigManager(Main plugin) {
        this.plugin = plugin;
    }

    /**
     * Читает config.yml. При ошибке возвращает false и оставляет прежние настройки,
     * чтобы опечатка при /shop reload не опустошила магазин.
     */
    public boolean load() {
        File file = new File(plugin.getDataFolder(), "config.yml");
        if (!file.exists()) {
            plugin.saveDefaultConfig();
        }

        YamlConfiguration fresh = new YamlConfiguration();
        try {
            fresh.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().log(Level.SEVERE, "Не удалось прочитать config.yml", e);
            return false;
        }

        ConfigurationSection root = fresh.getConfigurationSection("categories");
        if (root == null) {
            plugin.getLogger().severe("В config.yml нет раздела categories.");
            return false;
        }

        Map<String, Category> parsed = new LinkedHashMap<>();
        Set<Material> used = EnumSet.noneOf(Material.class);

        for (String id : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(id);
            if (section == null) {
                continue;
            }
            Material icon = Material.matchMaterial(section.getString("icon", "CHEST"));
            if (icon == null || !icon.isItem() || icon.isAir()) {
                plugin.getLogger().warning("Неверная иконка категории " + id + ", использую CHEST.");
                icon = Material.CHEST;
            }

            List<ShopItem> items = new ArrayList<>();
            ConfigurationSection itemSection = section.getConfigurationSection("items");
            if (itemSection != null) {
                for (String key : itemSection.getKeys(false)) {
                    Material material = Material.matchMaterial(key);
                    double price = itemSection.getDouble(key, -1);
                    if (material == null || !material.isItem() || material.isAir()) {
                        plugin.getLogger().warning("Неизвестный предмет " + key + " в категории " + id);
                    } else if (!Double.isFinite(price) || price <= 0) {
                        plugin.getLogger().warning("Неверная цена " + key + " в категории " + id);
                    } else if (!used.add(material)) {
                        plugin.getLogger().warning("Дубль предмета " + key + " в категории " + id + ", пропущен.");
                    } else {
                        items.add(new ShopItem(material, price));
                    }
                }
            }

            if (items.size() > ShopGUI.MAX_ITEMS) {
                plugin.getLogger().warning("В категории " + id + " больше " + ShopGUI.MAX_ITEMS
                        + " предметов, лишние не показаны.");
                items = items.subList(0, ShopGUI.MAX_ITEMS);
            }

            String key = id.toLowerCase(Locale.ROOT);
            parsed.put(key, new Category(key, section.getString("title", id), icon, List.copyOf(items)));
        }

        if (parsed.size() > ShopGUI.MAX_CATEGORIES) {
            plugin.getLogger().warning("В главном меню помещается только "
                    + ShopGUI.MAX_CATEGORIES + " категорий.");
        }

        config = fresh;
        categories = parsed;
        return true;
    }

    public Map<String, Category> categories() {
        return categories;
    }

    public Category category(String id) {
        return categories.get(id.toLowerCase(Locale.ROOT));
    }

    public String text(String path, String def) {
        return config.getString("messages." + path, def);
    }

    /** Строка с &-цветами в компонент без принудительного курсива. */
    public Component color(String raw) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(raw)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public void send(CommandSender target, String path, String def, String... replacements) {
        String raw = text("prefix", "&8[&bNymbusShop&8] &r") + text(path, def);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            raw = raw.replace(replacements[i], replacements[i + 1]);
        }
        target.sendMessage(color(raw));
    }

    public void sound(Player player, String path, String def) {
        String key = config.getString("sounds." + path, def);
        if (key != null && !key.isBlank()) {
            player.playSound(player.getLocation(), key, 1.0f, 1.0f);
        }
    }

    public String money(double value) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setGroupingSeparator(' ');
        String number = new DecimalFormat("#,##0.##", symbols).format(value);
        return config.getString("currency-format", "%amount% $").replace("%amount%", number);
    }
}
