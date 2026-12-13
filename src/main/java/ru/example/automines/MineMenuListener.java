package ru.example.automines;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import ru.example.automines.MineManager.BlockEntry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MineMenuListener implements Listener {

    private final AutoMines plugin;
    private final MineManager mineManager;
    private final WandManager wandManager;
    private final NamespacedKey weightKey;

    private static class MineSession {
        final String name;
        final Location pos1;
        final Location pos2;
        Location tpLoc;
        List<BlockEntry> blocks;
        int intervalSeconds;
        boolean hologram;

        MineSession(String name, Location pos1, Location pos2, Location tpLoc,
                    List<BlockEntry> blocks, int intervalSeconds, boolean hologram) {
            this.name = name;
            this.pos1 = pos1;
            this.pos2 = pos2;
            this.tpLoc = tpLoc;
            this.blocks = new ArrayList<>(blocks);
            this.intervalSeconds = intervalSeconds;
            this.hologram = hologram;
        }
    }

    private record MainMineHolder(String name) implements InventoryHolder {
        @Override public @NotNull Inventory getInventory() { return null; }
    }

    private record BlocksMineHolder(String name) implements InventoryHolder {
        @Override public @NotNull Inventory getInventory() { return null; }
    }

    private enum ChatMode { TIME, BLOCK_CHANCE }
    private record ChatState(ChatMode mode, int slot) {}

    private final Map<UUID, MineSession> sessions = new HashMap<>();
    private final Map<UUID, ChatState> waitingChat = new HashMap<>();

    public MineMenuListener(AutoMines plugin, MineManager mineManager, WandManager wandManager) {
        this.plugin = plugin;
        this.mineManager = mineManager;
        this.wandManager = wandManager;
        this.weightKey = new NamespacedKey(plugin, "block_weight");
    }

    public void openNewMineMenu(Player player, String name) {
        UUID uuid = player.getUniqueId();
        MineSession session = new MineSession(
                name,
                wandManager.getPos1(uuid),
                wandManager.getPos2(uuid),
                player.getLocation(),
                List.of(new BlockEntry(Material.STONE, 70), new BlockEntry(Material.IRON_ORE, 20), new BlockEntry(Material.DIAMOND_ORE, 10)),
                300,
                true
        );
        sessions.put(uuid, session);
        openMainMenu(player);
    }

    public void openEditMineMenu(Player player, String name) {
        UUID uuid = player.getUniqueId();
        MineSession session = new MineSession(
                name,
                mineManager.getMinCorner(name),
                mineManager.getMaxCorner(name),
                mineManager.getTeleportLocation(name),
                mineManager.getBlockEntries(name),
                mineManager.getInterval(name),
                mineManager.isHologramEnabled(name)
        );
        sessions.put(uuid, session);
        openMainMenu(player);
    }

    public void openMainMenu(Player player) {
        MineSession session = sessions.get(player.getUniqueId());
        if (session == null) return;

        Inventory inv = Bukkit.createInventory(new MainMineHolder(session.name), 27,
                Component.text("Автошахта: " + session.name, NamedTextColor.DARK_GRAY));

        ItemStack blocksBtn = createBtn(Material.DIAMOND_ORE,
                Component.text("Настроить блоки и шансы", NamedTextColor.AQUA, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false),
                List.of(
                        Component.text("Видов блоков: " + session.blocks.size(), NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false),
                        Component.text("Нажмите, чтобы выбрать руды", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)
                ));

        ItemStack clockBtn = createBtn(Material.CLOCK,
                Component.text("Время обновления", NamedTextColor.GOLD, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false),
                List.of(
                        Component.text("Интервал: " + session.intervalSeconds + " сек.", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false),
                        Component.text("Нажмите, чтобы ввести в чат", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)
                ));

        ItemStack tpBtn = createBtn(Material.ENDER_PEARL,
                Component.text("Точка телепорта при сбросе", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false),
                List.of(Component.text("Нажмите, чтобы задать вашу текущую позицию", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));

        ItemStack holoBtn = createBtn(Material.OAK_SIGN,
                Component.text("Голограмма таймера: " + (session.hologram ? "ВКЛ" : "ВЫКЛ"), NamedTextColor.WHITE, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false),
                List.of(Component.text("Нажмите, чтобы переключить", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));

        ItemStack saveBtn = createBtn(Material.EMERALD_BLOCK,
                Component.text("СОХРАНИТЬ И ЗАПУСТИТЬ", NamedTextColor.GREEN, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false),
                List.of(Component.text("Заполнит шахту и запустит таймер", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));

        inv.setItem(10, blocksBtn);
        inv.setItem(12, clockBtn);
        inv.setItem(14, tpBtn);
        inv.setItem(16, holoBtn);
        inv.setItem(26, saveBtn);

        player.openInventory(inv);
    }

    private void openBlocksMenu(Player player) {
        MineSession session = sessions.get(player.getUniqueId());
        if (session == null) return;

        Inventory inv = Bukkit.createInventory(new BlocksMineHolder(session.name), 54,
                Component.text("Блоки шахты (ПКМ — шанс)", NamedTextColor.DARK_GRAY));

        for (int i = 0; i < Math.min(session.blocks.size(), 53); i++) {
            BlockEntry entry = session.blocks.get(i);
            inv.setItem(i, attachWeightLore(new ItemStack(entry.material), entry.weight));
        }

        inv.setItem(53, createBtn(Material.EMERALD,
                Component.text("Сохранить блоки и вернуться", NamedTextColor.GREEN, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false),
                List.of()));

        player.openInventory(inv);
    }

    private ItemStack attachWeightLore(ItemStack stack, int weight) {
        ItemStack copy = stack.clone();
        copy.setAmount(1);
        ItemMeta meta = copy.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(weightKey, PersistentDataType.INTEGER, weight);
            meta.lore(List.of(
                    Component.text("Шанс/вес: " + weight + "%", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false),
                    Component.text("ПКМ — изменить процент", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)
            ));
            copy.setItemMeta(meta);
        }
        return copy;
    }

    private void syncBlocksFromInv(Inventory inv, MineSession session) {
        List<BlockEntry> updated = new ArrayList<>();
        for (int i = 0; i < 53; i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType().isAir() || !item.getType().isBlock()) continue;
            int w = 10;
            if (item.hasItemMeta()) {
                Integer stored = item.getItemMeta().getPersistentDataContainer().get(weightKey, PersistentDataType.INTEGER);
                if (stored != null) w = stored;
            }
            updated.add(new BlockEntry(item.getType(), w));
            inv.setItem(i, attachWeightLore(new ItemStack(item.getType()), w));
        }
        session.blocks = updated;
    }

    private ItemStack createBtn(Material mat, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(name);
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onInvClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        UUID uuid = player.getUniqueId();
        MineSession session = sessions.get(uuid);
        if (session == null) return;

        if (top.getHolder() instanceof MainMineHolder) {
            event.setCancelled(true);
            if (event.getClickedInventory() != top) return;

            int slot = event.getSlot();
            if (slot == 10) {
                openBlocksMenu(player);
            } else if (slot == 12) {
                player.closeInventory();
                waitingChat.put(uuid, new ChatState(ChatMode.TIME, -1));
                player.sendMessage(Component.text("Напишите в чат время обновления в секундах (например: 300) или минутах (5m):", NamedTextColor.YELLOW));
            } else if (slot == 14) {
                session.tpLoc = player.getLocation();
                player.sendMessage(Component.text("Точка телепортации при сбросе установлена на вашу позицию!", NamedTextColor.GREEN));
                openMainMenu(player);
            } else if (slot == 16) {
                session.hologram = !session.hologram;
                openMainMenu(player);
            } else if (slot == 26) {
                sessions.remove(uuid);
                mineManager.saveMine(session.name, session.pos1, session.pos2, session.tpLoc,
                        session.blocks, session.intervalSeconds, session.hologram);
                player.closeInventory();
                player.sendMessage(Component.text("Автошахта '" + session.name + "' сохранена и запущена!", NamedTextColor.GREEN));
            }
            return;
        }

        if (top.getHolder() instanceof BlocksMineHolder) {
            if (event.getClickedInventory() == top) {
                int slot = event.getSlot();
                if (slot == 53) {
                    event.setCancelled(true);
                    syncBlocksFromInv(top, session);
                    openMainMenu(player);
                    return;
                }
                if (event.getClick() == ClickType.RIGHT) {
                    ItemStack clicked = top.getItem(slot);
                    if (clicked != null && !clicked.getType().isAir() && clicked.getType().isBlock()) {
                        event.setCancelled(true);
                        syncBlocksFromInv(top, session);
                        int idx = 0;
                        for (int i = 0; i < slot; i++) {
                            ItemStack prev = top.getItem(i);
                            if (prev != null && !prev.getType().isAir() && prev.getType().isBlock()) idx++;
                        }
                        waitingChat.put(uuid, new ChatState(ChatMode.BLOCK_CHANCE, idx));
                        player.closeInventory();
                        player.sendMessage(Component.text("Напишите в чат процент/шанс для этого блока (от 1 до 100):", NamedTextColor.YELLOW));
                        return;
                    }
                }
            }
            Bukkit.getScheduler().runTask(plugin, () -> syncBlocksFromInv(top, session));
        }
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        if (!waitingChat.containsKey(uuid)) return;

        event.setCancelled(true);
        ChatState state = waitingChat.get(uuid);
        String msg = PlainTextComponentSerializer.plainText().serialize(event.message()).trim().toLowerCase();

        try {
            if (state.mode() == ChatMode.TIME) {
                int sec;
                if (msg.endsWith("m") || msg.endsWith("м")) {
                    sec = Integer.parseInt(msg.substring(0, msg.length() - 1).trim()) * 60;
                } else {
                    sec = Integer.parseInt(msg.replace("s", "").replace("с", "").trim());
                }
                if (sec < 5) throw new NumberFormatException();

                waitingChat.remove(uuid);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    MineSession s = sessions.get(uuid);
                    if (s != null) s.intervalSeconds = sec;
                    openMainMenu(player);
                });
            } else if (state.mode() == ChatMode.BLOCK_CHANCE) {
                int chance = Integer.parseInt(msg.replace("%", "").trim());
                if (chance < 1 || chance > 100) throw new NumberFormatException();

                waitingChat.remove(uuid);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    MineSession s = sessions.get(uuid);
                    if (s != null && state.slot() >= 0 && state.slot() < s.blocks.size()) {
                        s.blocks.get(state.slot()).weight = chance;
                    }
                    openBlocksMenu(player);
                });
            }
        } catch (NumberFormatException e) {
            player.sendMessage(Component.text("Ошибка! Введите корректное число:", NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        waitingChat.remove(uuid);
        sessions.remove(uuid);
    }
}
