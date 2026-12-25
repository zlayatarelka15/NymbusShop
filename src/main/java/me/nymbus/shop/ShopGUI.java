package me.nymbus.shop;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ShopGUI {

    private static final int[] ITEM_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };
    private static final int[] CATEGORY_SLOTS = {10, 12, 14, 16, 19, 21, 23, 25};

    public static final int MAX_ITEMS = 28;
    public static final int MAX_CATEGORIES = 8;
    public static final int BACK_SLOT = 48;
    public static final int BALANCE_SLOT = 49;
    public static final int CLOSE_SLOT = 50;
    public static final int MAIN_CLOSE_SLOT = 31;

    /** Метка наших инвентарей и карта "слот -> действие". */
    public static final class ShopHolder implements InventoryHolder {
        private final ConfigManager.Category category; // null для главного меню
        private final Map<Integer, ConfigManager.ShopItem> items = new HashMap<>();
        private final Map<Integer, String> categorySlots = new HashMap<>();
        private Inventory inventory;

        private ShopHolder(ConfigManager.Category category) {
            this.category = category;
        }

        public ConfigManager.Category category() {
            return category;
        }

        public ConfigManager.ShopItem item(int slot) {
            return items.get(slot);
        }

        public String categoryAt(int slot) {
            return categorySlots.get(slot);
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }

    private final Main plugin;

    public ShopGUI(Main plugin) {
        this.plugin = plugin;
    }

    public void openMain(Player player) {
        ConfigManager cfg = plugin.configManager();
        ShopHolder holder = new ShopHolder(null);
        Inventory inv = Bukkit.createInventory(holder, 36, cfg.color(cfg.text("main-title", "&8Магазин")));
        holder.inventory = inv;
        fill(inv);

        int index = 0;
        for (ConfigManager.Category category : cfg.categories().values()) {
            if (index >= CATEGORY_SLOTS.length) {
                break;
            }
            int slot = CATEGORY_SLOTS[index++];
            inv.setItem(slot, button(category.icon(), cfg.color("&e&l" + category.title()), List.of(
                    cfg.color("&7Товаров: &f" + category.items().size()),
                    cfg.color("&aНажмите, чтобы открыть"))));
            holder.categorySlots.put(slot, category.id());
        }

        inv.setItem(MAIN_CLOSE_SLOT, button(Material.BARRIER, cfg.color("&cЗакрыть"), List.of()));
        player.openInventory(inv);
    }

    public void openCategory(Player player, ConfigManager.Category category) {
        ConfigManager cfg = plugin.configManager();
        ShopHolder holder = new ShopHolder(category);
        Inventory inv = Bukkit.createInventory(holder, 54, cfg.color("&8" + category.title()));
        holder.inventory = inv;
        fill(inv);

        for (int i = 0; i < category.items().size(); i++) {
            ConfigManager.ShopItem item = category.items().get(i);
            int slot = ITEM_SLOTS[i];
            // Имя переводится клиентом игрока (русский клиент увидит русское название).
            Component name = cfg.color("&f").append(Component.translatable(item.material().translationKey()));
            inv.setItem(slot, button(item.material(), name, List.of(
                    cfg.color("&7Цена за 1 шт.: &a" + cfg.money(item.price())),
                    Component.empty(),
                    cfg.color("&eЛКМ &7— 1 шт. за &a" + cfg.money(item.price())),
                    cfg.color("&eПКМ &7— 16 шт. за &a" + cfg.money(item.price() * 16)),
                    cfg.color("&eShift+ЛКМ &7— 64 шт. за &a" + cfg.money(item.price() * 64)))));
            holder.items.put(slot, item);
        }

        inv.setItem(BACK_SLOT, button(Material.ARROW, cfg.color("&eНазад"), List.of()));
        updateBalance(player, inv);
        inv.setItem(CLOSE_SLOT, button(Material.BARRIER, cfg.color("&cЗакрыть"), List.of()));
        player.openInventory(inv);
    }

    public void updateBalance(Player player, Inventory inv) {
        ConfigManager cfg = plugin.configManager();
        var economy = plugin.economy();
        String balance = economy == null ? "недоступен" : cfg.money(economy.getBalance(player));
        inv.setItem(BALANCE_SLOT, button(Material.GOLD_NUGGET, cfg.color("&6Ваш баланс"),
                List.of(cfg.color("&f" + balance))));
    }

    private void fill(Inventory inv) {
        ItemStack pane = button(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), List.of());
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, pane);
        }
    }

    private ItemStack button(Material material, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(name);
        if (!lore.isEmpty()) {
            meta.lore(new ArrayList<>(lore));
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        stack.setItemMeta(meta);
        return stack;
    }
}
