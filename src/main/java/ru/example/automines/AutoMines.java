package ru.example.automines;

import org.bukkit.plugin.java.JavaPlugin;

public class AutoMines extends JavaPlugin {

    @Override
    public void onEnable() {
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        getLogger().info("Плагин AutoMines (v" + getPluginMeta().getVersion() + ") успешно включен!");
    }

    @Override
    public void onDisable() {
        getLogger().info("Плагин AutoMines выключен.");
    }
}
