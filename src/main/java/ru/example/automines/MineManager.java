package ru.example.automines;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class MineManager {

    public static class BlockEntry {
        public Material material;
        public int weight;

        public BlockEntry(Material material, int weight) {
            this.material = material;
            this.weight = weight;
        }
    }

    private final AutoMines plugin;
    private final Map<String, BukkitTask> activeTasks = new HashMap<>();
    private final Map<String, UUID> hologramIds = new HashMap<>();
    private final Map<String, Integer> remainingTimes = new HashMap<>();

    public MineManager(AutoMines plugin) {
        this.plugin = plugin;
    }

    public void loadAndStartAll() {
        for (String name : getAllMineNames()) {
            createWorldGuardRegion(name);
            startMineCycle(name);
        }
    }

    public void shutdownAll() {
        activeTasks.values().forEach(BukkitTask::cancel);
        activeTasks.clear();
        for (String name : new ArrayList<>(hologramIds.keySet())) {
            removeHologram(name);
        }
    }

    public boolean exists(String name) {
        return plugin.getConfig().contains("mines." + name.toLowerCase());
    }

    public List<String> getAllMineNames() {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("mines");
        if (sec == null) return List.of();
        return new ArrayList<>(sec.getKeys(false));
    }

    public int getInterval(String name) {
        return plugin.getConfig().getInt("mines." + name.toLowerCase() + ".interval", 300);
    }

    public int getRemainingTime(String name) {
        return remainingTimes.getOrDefault(name.toLowerCase(), getInterval(name));
    }

    public boolean isHologramEnabled(String name) {
        return plugin.getConfig().getBoolean("mines." + name.toLowerCase() + ".hologram", true);
    }

    public Location getTeleportLocation(String name) {
        String path = "mines." + name.toLowerCase() + ".tp";
        String worldName = plugin.getConfig().getString(path + ".world");
        World world = worldName != null ? Bukkit.getWorld(worldName) : null;
        if (world == null) return null;
        return new Location(
                world,
                plugin.getConfig().getDouble(path + ".x"),
                plugin.getConfig().getDouble(path + ".y"),
                plugin.getConfig().getDouble(path + ".z"),
                (float) plugin.getConfig().getDouble(path + ".yaw"),
                (float) plugin.getConfig().getDouble(path + ".pitch")
        );
    }

    public List<BlockEntry> getBlockEntries(String name) {
        List<BlockEntry> list = new ArrayList<>();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("mines." + name.toLowerCase() + ".blocks");
        if (sec == null) return list;

        for (String key : sec.getKeys(false)) {
            Material mat = Material.matchMaterial(key);
            int weight = sec.getInt(key, 10);
            if (mat != null && mat.isBlock()) {
                list.add(new BlockEntry(mat, weight));
            }
        }
        return list;
    }

    public void saveMine(String rawName, Location pos1, Location pos2, Location tpLoc,
                         List<BlockEntry> blocks, int intervalSec, boolean hologram) {
        String key = rawName.toLowerCase();
        String path = "mines." + key;

        int minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        int minY = Math.min(pos1.getBlockY(), pos2.getBlockY());
        int minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());
        int maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        int maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
        int maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());

        plugin.getConfig().set(path + ".displayName", rawName);
        plugin.getConfig().set(path + ".world", pos1.getWorld().getName());
        plugin.getConfig().set(path + ".minX", minX);
        plugin.getConfig().set(path + ".minY", minY);
        plugin.getConfig().set(path + ".minZ", minZ);
        plugin.getConfig().set(path + ".maxX", maxX);
        plugin.getConfig().set(path + ".maxY", maxY);
        plugin.getConfig().set(path + ".maxZ", maxZ);
        plugin.getConfig().set(path + ".interval", intervalSec);
        plugin.getConfig().set(path + ".hologram", hologram);

        if (tpLoc != null && tpLoc.getWorld() != null) {
            plugin.getConfig().set(path + ".tp.world", tpLoc.getWorld().getName());
            plugin.getConfig().set(path + ".tp.x", tpLoc.getX());
            plugin.getConfig().set(path + ".tp.y", tpLoc.getY());
            plugin.getConfig().set(path + ".tp.z", tpLoc.getZ());
            plugin.getConfig().set(path + ".tp.yaw", tpLoc.getYaw());
            plugin.getConfig().set(path + ".tp.pitch", tpLoc.getPitch());
        }

        plugin.getConfig().set(path + ".blocks", null);
        for (BlockEntry entry : blocks) {
            if (entry != null && entry.material != null && entry.weight > 0) {
                plugin.getConfig().set(path + ".blocks." + entry.material.name(), entry.weight);
            }
        }

        plugin.saveConfig();
        createWorldGuardRegion(key);
        startMineCycle(key);
    }

    public boolean deleteMine(String rawName) {
        String key = rawName.toLowerCase();
        if (!exists(key)) return false;

        BukkitTask task = activeTasks.remove(key);
        if (task != null) task.cancel();
        remainingTimes.remove(key);
        removeHologram(key);
        removeWorldGuardRegion(key);

        plugin.getConfig().set("mines." + key, null);
        plugin.saveConfig();
        return true;
    }

    public void startMineCycle(String rawName) {
        String key = rawName.toLowerCase();
        BukkitTask old = activeTasks.remove(key);
        if (old != null) old.cancel();

        if (!exists(key)) return;
        refillMine(key);
        int interval = getInterval(key);

        BukkitTask task = new BukkitRunnable() {
            int timeLeft = interval;

            @Override
            public void run() {
                if (!exists(key)) {
                    removeHologram(key);
                    this.cancel();
                    return;
                }

                if (timeLeft <= 0) {
                    refillMine(key);
                    timeLeft = getInterval(key);
                }

                remainingTimes.put(key, timeLeft);
                if (isHologramEnabled(key)) {
                    updateHologram(key, timeLeft);
                } else {
                    removeHologram(key);
                }
                timeLeft--;
            }
        }.runTaskTimer(plugin, 0L, 20L);

        activeTasks.put(key, task);
    }

    public void refillMine(String rawName) {
        String key = rawName.toLowerCase();
        String path = "mines." + key;
        String worldName = plugin.getConfig().getString(path + ".world");
        World world = worldName != null ? Bukkit.getWorld(worldName) : null;
        if (world == null) return;

        int minX = plugin.getConfig().getInt(path + ".minX");
        int minY = plugin.getConfig().getInt(path + ".minY");
        int minZ = plugin.getConfig().getInt(path + ".minZ");
        int maxX = plugin.getConfig().getInt(path + ".maxX");
        int maxY = plugin.getConfig().getInt(path + ".maxY");
        int maxZ = plugin.getConfig().getInt(path + ".maxZ");

        Location safeTp = getTeleportLocation(key);
        if (safeTp == null) {
            safeTp = new Location(world, (minX + maxX) / 2.0 + 0.5, maxY + 1.5, (minZ + maxZ) / 2.0 + 0.5);
        }

        for (Player p : world.getPlayers()) {
            Location pLoc = p.getLocation();
            if (pLoc.getBlockX() >= minX && pLoc.getBlockX() <= maxX
                    && pLoc.getBlockY() >= minY && pLoc.getBlockY() <= maxY + 1
                    && pLoc.getBlockZ() >= minZ && pLoc.getBlockZ() <= maxZ) {
                p.teleport(safeTp);
                p.sendMessage(Component.text("Шахта обновилась! Вы перенесены наверх.", NamedTextColor.YELLOW));
            }
        }

        List<BlockEntry> entries = getBlockEntries(key);
        if (entries.isEmpty()) {
            entries = List.of(new BlockEntry(Material.STONE, 100));
        }

        int totalWeight = 0;
        for (BlockEntry e : entries) {
            totalWeight += Math.max(1, e.weight);
        }

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Material chosen = pickWeightedMaterial(entries, totalWeight);
                    Block block = world.getBlockAt(x, y, z);
                    if (block.getType() != chosen) {
                        block.setType(chosen, false);
                    }
                }
            }
        }
    }

    private Material pickWeightedMaterial(List<BlockEntry> entries, int totalWeight) {
        int r = ThreadLocalRandom.current().nextInt(totalWeight);
        int cumulative = 0;
        for (BlockEntry e : entries) {
            cumulative += Math.max(1, e.weight);
            if (r < cumulative) {
                return e.material;
            }
        }
        return entries.get(0).material;
    }

    private void updateHologram(String key, int secondsLeft) {
        String path = "mines." + key;
        String worldName = plugin.getConfig().getString(path + ".world");
        World world = worldName != null ? Bukkit.getWorld(worldName) : null;
        if (world == null) return;

        double centerX = (plugin.getConfig().getInt(path + ".minX") + plugin.getConfig().getInt(path + ".maxX")) / 2.0 + 0.5;
        double topY = plugin.getConfig().getInt(path + ".maxY") + 2.2;
        double centerZ = (plugin.getConfig().getInt(path + ".minZ") + plugin.getConfig().getInt(path + ".maxZ")) / 2.0 + 0.5;

        if (!world.isChunkLoaded(((int) centerX) >> 4, ((int) centerZ) >> 4)) return;

        Location holoLoc = new Location(world, centerX, topY, centerZ);
        TextDisplay display = getOrCreateHologram(key, holoLoc);
        if (display == null) return;

        String title = plugin.getConfig().getString(path + ".displayName", key);
        String formattedTime = String.format("%d:%02d", secondsLeft / 60, secondsLeft % 60);

        display.text(Component.text()
                .append(Component.text("Шахта: " + title + "\n", NamedTextColor.GOLD, TextDecoration.BOLD))
                .append(Component.text("Обновление: ", NamedTextColor.GRAY))
                .append(Component.text(formattedTime, NamedTextColor.GREEN, TextDecoration.BOLD))
                .build());
    }

    private TextDisplay getOrCreateHologram(String key, Location holoLoc) {
        UUID existing = hologramIds.get(key);
        if (existing != null) {
            Entity ent = Bukkit.getEntity(existing);
            if (ent instanceof TextDisplay td && td.isValid()) return td;
        }

        for (Entity nearby : holoLoc.getWorld().getNearbyEntities(holoLoc, 3.0, 3.0, 3.0)) {
            if (nearby instanceof TextDisplay && nearby.getScoreboardTags().contains("automine_holo_" + key)) {
                nearby.remove();
            }
        }

        TextDisplay display = (TextDisplay) holoLoc.getWorld().spawnEntity(holoLoc, EntityType.TEXT_DISPLAY);
        display.setBillboard(Display.Billboard.CENTER);
        display.setBackgroundColor(Color.fromARGB(140, 0, 0, 0));
        display.setShadowed(true);
        display.setPersistent(false);
        display.addScoreboardTag("automine_holo_" + key);
        hologramIds.put(key, display.getUniqueId());
        return display;
    }

    private void removeHologram(String key) {
        UUID uuid = hologramIds.remove(key);
        if (uuid != null) {
            Entity ent = Bukkit.getEntity(uuid);
            if (ent != null) ent.remove();
        }
    }

    public Location getMinCorner(String key) {
        String path = "mines." + key.toLowerCase();
        World w = Bukkit.getWorld(plugin.getConfig().getString(path + ".world", ""));
        if (w == null) return null;
        return new Location(w, plugin.getConfig().getInt(path + ".minX"), plugin.getConfig().getInt(path + ".minY"), plugin.getConfig().getInt(path + ".minZ"));
    }

    public Location getMaxCorner(String key) {
        String path = "mines." + key.toLowerCase();
        World w = Bukkit.getWorld(plugin.getConfig().getString(path + ".world", ""));
        if (w == null) return null;
        return new Location(w, plugin.getConfig().getInt(path + ".maxX"), plugin.getConfig().getInt(path + ".maxY"), plugin.getConfig().getInt(path + ".maxZ"));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void createWorldGuardRegion(String key) {
        Plugin wg = Bukkit.getPluginManager().getPlugin("WorldGuard");
        if (wg == null || !wg.isEnabled()) return;

        Location min = getMinCorner(key);
        Location max = getMaxCorner(key);
        if (min == null || max == null) return;

        try {
            Class<?> wgClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object wgInstance = wgClass.getMethod("getInstance").invoke(null);
            Object platform = wgInstance.getClass().getMethod("getPlatform").invoke(wgInstance);
            Object container = platform.getClass().getMethod("getRegionContainer").invoke(platform);

            Class<?> adapterClass = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Object weWorld = adapterClass.getMethod("adapt", World.class).invoke(null, min.getWorld());
            Object regionManager = container.getClass().getMethod("get", Class.forName("com.sk89q.worldedit.world.World")).invoke(container, weWorld);
            if (regionManager == null) return;

            String rgName = "automine_" + key;
            regionManager.getClass().getMethod("removeRegion", String.class).invoke(regionManager, rgName);

            Class<?> bv3 = Class.forName("com.sk89q.worldedit.math.BlockVector3");
            Method at = bv3.getMethod("at", int.class, int.class, int.class);
            Object p1 = at.invoke(null, min.getBlockX(), min.getBlockY(), min.getBlockZ());
            Object p2 = at.invoke(null, max.getBlockX(), max.getBlockY(), max.getBlockZ());

            Class<?> cuboid = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion");
            Object region = cuboid.getConstructor(String.class, bv3, bv3).newInstance(rgName, p1, p2);
            region.getClass().getMethod("setPriority", int.class).invoke(region, 10000);

            Class<?> flagsClass = Class.forName("com.sk89q.worldguard.protection.flags.Flags");
            Class<?> flagClass = Class.forName("com.sk89q.worldguard.protection.flags.Flag");
            Class<?> stateClass = Class.forName("com.sk89q.worldguard.protection.flags.StateFlag$State");
            Object allow = Enum.valueOf((Class<Enum>) stateClass, "ALLOW");

            Method setFlag = region.getClass().getMethod("setFlag", flagClass, Object.class);
            setFlag.invoke(region, flagsClass.getField("BLOCK_BREAK").get(null), allow);
            setFlag.invoke(region, flagsClass.getField("BUILD").get(null), allow);

            regionManager.getClass().getMethod("addRegion", Class.forName("com.sk89q.worldguard.protection.regions.ProtectedRegion"))
                    .invoke(regionManager, region);
        } catch (Exception ignored) {}
    }

    private void removeWorldGuardRegion(String key) {
        Plugin wg = Bukkit.getPluginManager().getPlugin("WorldGuard");
        if (wg == null || !wg.isEnabled()) return;
        Location min = getMinCorner(key);
        if (min == null) return;

        try {
            Class<?> wgClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object wgInstance = wgClass.getMethod("getInstance").invoke(null);
            Object platform = wgInstance.getClass().getMethod("getPlatform").invoke(wgInstance);
            Object container = platform.getClass().getMethod("getRegionContainer").invoke(platform);

            Class<?> adapterClass = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Object weWorld = adapterClass.getMethod("adapt", World.class).invoke(null, min.getWorld());
            Object regionManager = container.getClass().getMethod("get", Class.forName("com.sk89q.worldedit.world.World")).invoke(container, weWorld);
            if (regionManager != null) {
                regionManager.getClass().getMethod("removeRegion", String.class).invoke(regionManager, "automine_" + key);
            }
        } catch (Exception ignored) {}
    }
}
