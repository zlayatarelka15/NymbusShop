package me.nymbus.shop;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class Main extends JavaPlugin {

    private ConfigManager configManager;
    private ShopGUI shopGUI;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        configManager = new ConfigManager(this);
        if (!configManager.load()) {
            getLogger().severe("config.yml не загружен. Исправьте ошибки и перезапустите сервер.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        shopGUI = new ShopGUI(this);
        getServer().getPluginManager().registerEvents(new ShopListener(this), this);

        PluginCommand command = getCommand("shop");
        if (command != null) {
            ShopCommand executor = new ShopCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
    }

    @Override
    public void onDisable() {
        closeShopInventories();
    }

    /** Закрывает все открытые меню магазина (перезагрузка и выключение). */
    public void closeShopInventories() {
        for (Player player : getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof ShopGUI.ShopHolder) {
                player.closeInventory();
            }
        }
    }

    /**
     * Провайдер экономики запрашивается при каждом обращении: экономический плагин
     * может зарегистрироваться позже нас или быть заменён.
     */
    public Economy economy() {
        RegisteredServiceProvider<Economy> provider =
                getServer().getServicesManager().getRegistration(Economy.class);
        return provider == null ? null : provider.getProvider();
    }

    public ConfigManager configManager() {
        return configManager;
    }

    public ShopGUI shopGUI() {
        return shopGUI;
    }
}
