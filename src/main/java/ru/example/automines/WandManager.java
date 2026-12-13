package ru.example.automines;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class WandManager implements Listener {

    private final NamespacedKey wandKey;
    private final Map<UUID, Location> pos1Map = new HashMap<>();
    private final Map<UUID, Location> pos2Map = new HashMap<>();

    public WandManager(AutoMines plugin) {
        this.wandKey = new NamespacedKey(plugin, "mine_wand");
    }

    public void giveWand(Player player) {
        ItemStack wand = new ItemStack(Material.NETHERITE_PICKAXE);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("Кирка выделения шахты", NamedTextColor.GOLD, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("ПКМ по блоку — Точка 1", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false),
                    Component.text("ЛКМ по блоку — Точка 2", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false)
            ));
            meta.addEnchant(Enchantment.EFFICIENCY, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
            meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
            wand.setItemMeta(meta);
        }
        player.getInventory().addItem(wand);
        player.sendMessage(Component.text("Кирка выделения выдана! ПКМ — Точка 1, ЛКМ — Точка 2.", NamedTextColor.GREEN));
    }

    public boolean isWand(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    public Location getPos1(UUID uuid) {
        return pos1Map.get(uuid);
    }

    public Location getPos2(UUID uuid) {
        return pos2Map.get(uuid);
    }

    public boolean hasFullSelection(UUID uuid) {
        Location p1 = pos1Map.get(uuid);
        Location p2 = pos2Map.get(uuid);
        return p1 != null && p2 != null && p1.getWorld() != null && p1.getWorld().equals(p2.getWorld());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!isWand(player.getInventory().getItemInMainHand())) return;

        Block block = event.getClickedBlock();
        if (block == null) return;

        Action action = event.getAction();
        UUID uuid = player.getUniqueId();
        Location loc = block.getLocation();

        if (action == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            pos1Map.put(uuid, loc);
            player.sendMessage(Component.text(
                    String.format("Точка 1 установлена: X=%d, Y=%d, Z=%d%s",
                            loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), formatVolumeHint(uuid)),
                    NamedTextColor.LIGHT_PURPLE
            ));
        } else if (action == Action.LEFT_CLICK_BLOCK) {
            event.setCancelled(true);
            pos2Map.put(uuid, loc);
            player.sendMessage(Component.text(
                    String.format("Точка 2 установлена: X=%d, Y=%d, Z=%d%s",
                            loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), formatVolumeHint(uuid)),
                    NamedTextColor.LIGHT_PURPLE
            ));
        }
    }

    private String formatVolumeHint(UUID uuid) {
        if (!hasFullSelection(uuid)) return "";
        Location p1 = pos1Map.get(uuid);
        Location p2 = pos2Map.get(uuid);
        long dx = Math.abs(p1.getBlockX() - p2.getBlockX()) + 1;
        long dy = Math.abs(p1.getBlockY() - p2.getBlockY()) + 1;
        long dz = Math.abs(p1.getBlockZ() - p2.getBlockZ()) + 1;
        return " (Объём: " + (dx * dy * dz) + " блоков)";
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        pos1Map.remove(uuid);
        pos2Map.remove(uuid);
    }
}
