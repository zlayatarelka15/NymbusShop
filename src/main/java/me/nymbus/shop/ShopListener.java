package me.nymbus.shop;

import net.kyori.adventure.text.Component;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.Map;

public final class ShopListener implements Listener {

    private final Main plugin;

    public ShopListener(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof ShopGUI.ShopHolder holder)) {
            return;
        }

        // Отменяем ЛЮБОЙ клик, включая инвентарь игрока: shift-клик, цифры, F, Q, двойной клик.
        boolean alreadyCancelled = event.isCancelled();
        event.setCancelled(true);
        event.setResult(Event.Result.DENY);

        if (alreadyCancelled || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= top.getSize()) {
            return;
        }
        ClickType click = event.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT && click != ClickType.SHIFT_LEFT) {
            return;
        }

        if (holder.category() == null) {
            handleMain(player, holder, slot);
        } else {
            handleCategory(player, holder, slot, click);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ShopGUI.ShopHolder) {
            event.setCancelled(true);
            event.setResult(Event.Result.DENY);
        }
    }

    private void handleMain(Player player, ShopGUI.ShopHolder holder, int slot) {
        if (slot == ShopGUI.MAIN_CLOSE_SLOT) {
            later(player, holder, player::closeInventory);
            return;
        }
        String id = holder.categoryAt(slot);
        if (id == null) {
            return;
        }
        later(player, holder, () -> {
            ConfigManager.Category category = plugin.configManager().category(id);
            if (category != null) {
                plugin.shopGUI().openCategory(player, category);
            }
        });
    }

    private void handleCategory(Player player, ShopGUI.ShopHolder holder, int slot, ClickType click) {
        if (slot == ShopGUI.BACK_SLOT) {
            later(player, holder, () -> plugin.shopGUI().openMain(player));
            return;
        }
        if (slot == ShopGUI.CLOSE_SLOT) {
            later(player, holder, player::closeInventory);
            return;
        }
        ConfigManager.ShopItem item = holder.item(slot);
        if (item == null) {
            return;
        }
        int amount = switch (click) {
            case RIGHT -> 16;
            case SHIFT_LEFT -> 64;
            default -> 1;
        };
        buy(player, item, amount);
        plugin.shopGUI().updateBalance(player, holder.getInventory());
    }

    /** Открывать и закрывать инвентарь внутри InventoryClickEvent небезопасно: делаем это тиком позже. */
    private void later(Player player, ShopGUI.ShopHolder holder, Runnable action) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()
                    && player.getOpenInventory().getTopInventory().getHolder() == holder) {
                action.run();
            }
        });
    }

    private void buy(Player player, ConfigManager.ShopItem item, int amount) {
        ConfigManager cfg = plugin.configManager();
        if (!player.hasPermission("nymbusshop.use")) {
            fail(player, "no-permission", "&cНет прав.");
            return;
        }
        Economy economy = plugin.economy();
        if (economy == null) {
            fail(player, "no-economy", "&cЭкономика недоступна.");
            return;
        }

        Material material = item.material();
        // 1. Место проверяется до списания денег.
        if (freeSpace(player.getInventory(), material) < amount) {
            fail(player, "no-space", "&cНедостаточно места в инвентаре.");
            return;
        }

        // 2. Баланс и списание.
        double price = item.price() * amount;
        if (!economy.has(player, price)) {
            fail(player, "no-money", "&cНедостаточно денег. Нужно: &f%price%",
                    "%price%", cfg.money(price));
            return;
        }
        EconomyResponse response = economy.withdrawPlayer(player, price);
        if (!response.transactionSuccess()) {
            fail(player, "transaction-failed", "&cОшибка оплаты, покупка отменена.");
            return;
        }

        // 3. Выдача. Остатка быть не должно, но на всякий случай возвращаем за него деньги.
        int notGiven = give(player.getInventory(), material, amount);
        if (notGiven > 0) {
            double refund = item.price() * notGiven;
            if (!economy.depositPlayer(player, refund).transactionSuccess()) {
                plugin.getLogger().severe("Не удалось вернуть " + refund + " игроку " + player.getName());
            }
            price -= refund;
        }
        int given = amount - notGiven;
        if (given == 0) {
            fail(player, "no-space", "&cНедостаточно места в инвентаре.");
            return;
        }

        // Название предмета подставляется компонентом, чтобы клиент перевёл его на свой язык.
        String raw = (cfg.text("prefix", "&8[&bNymbusShop&8] &r")
                + cfg.text("success", "&aКуплено &f%amount% x %item% &aза &f%price%"))
                .replace("%amount%", String.valueOf(given))
                .replace("%price%", cfg.money(price));
        player.sendMessage(cfg.color(raw).replaceText(builder -> builder
                .matchLiteral("%item%")
                .replacement(Component.translatable(material.translationKey()))));
        cfg.sound(player, "success", "minecraft:entity.experience_orb.pickup");
        plugin.getLogger().info(player.getName() + " купил " + given + " " + material.name()
                + " за " + price);
    }

    private void fail(Player player, String path, String def, String... replacements) {
        plugin.configManager().send(player, path, def, replacements);
        plugin.configManager().sound(player, "deny", "minecraft:entity.villager.no");
    }

    /** Свободное место в 36 основных слотах: пустые слоты и неполные стаки. */
    private int freeSpace(PlayerInventory inventory, Material material) {
        ItemStack sample = new ItemStack(material);
        int max = material.getMaxStackSize();
        int space = 0;
        for (ItemStack stack : inventory.getStorageContents()) {
            if (stack == null || stack.getType().isAir()) {
                space += max;
            } else if (stack.isSimilar(sample)) {
                space += Math.max(0, max - stack.getAmount());
            }
        }
        return space;
    }

    /** Выдаёт предметы обычными стаками и возвращает количество невыданных. */
    private int give(PlayerInventory inventory, Material material, int amount) {
        int remaining = amount;
        int notGiven = 0;
        while (remaining > 0) {
            int size = Math.min(remaining, material.getMaxStackSize());
            Map<Integer, ItemStack> leftover = inventory.addItem(new ItemStack(material, size));
            for (ItemStack stack : leftover.values()) {
                notGiven += stack.getAmount();
            }
            remaining -= size;
        }
        return notGiven;
    }
}
