package ru.example.automines;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class AutoMines extends JavaPlugin {

    private WandManager wandManager;
    private MineManager mineManager;
    private MineMenuListener menuListener;

    @Override
    public void onEnable() {
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }

        this.wandManager = new WandManager(this);
        this.mineManager = new MineManager(this);
        this.menuListener = new MineMenuListener(this, mineManager, wandManager);

        Bukkit.getPluginManager().registerEvents(wandManager, this);
        Bukkit.getPluginManager().registerEvents(menuListener, this);

        MineCommands commands = new MineCommands(wandManager, mineManager, menuListener);
        PluginCommand wandCmd = getCommand("minewand");
        if (wandCmd != null) {
            wandCmd.setExecutor(commands);
        }

        PluginCommand mineCmd = getCommand("automine");
        if (mineCmd != null) {
            mineCmd.setExecutor(commands);
            mineCmd.setTabCompleter(commands);
        }

        this.mineManager.loadAndStartAll();
        getLogger().info("Плагин AutoMines (v" + getPluginMeta().getVersion() + ") успешно включен!");
    }

    @Override
    public void onDisable() {
        if (mineManager != null) {
            mineManager.shutdownAll();
        }
    }
}
