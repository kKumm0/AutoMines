package ru.example.automines;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.List;

public class MineCommands implements CommandExecutor, TabCompleter {

    private final WandManager wandManager;
    private final MineManager mineManager;
    private final MineMenuListener menuListener;

    public MineCommands(WandManager wandManager, MineManager mineManager, MineMenuListener menuListener) {
        this.wandManager = wandManager;
        this.mineManager = mineManager;
        this.menuListener = menuListener;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String... rawArgs) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Команда доступна только игрокам!", NamedTextColor.RED));
            return true;
        }

        if (command.getName().equalsIgnoreCase("minewand")) {
            wandManager.giveWand(player);
            return true;
        }

        if (command.getName().equalsIgnoreCase("automine")) {
            List<String> args = Arrays.asList(rawArgs);
            if (args.isEmpty()) {
                sendHelp(player);
                return true;
            }

            String sub = args.get(0).toLowerCase();

            if (sub.equals("new") && args.size() == 2) {
                String name = args.get(1);
                if (!wandManager.hasFullSelection(player.getUniqueId())) {
                    player.sendMessage(Component.text("Сначала выделите 2 точки шахты киркой (/minewand)!", NamedTextColor.RED));
                    return true;
                }
                if (mineManager.exists(name)) {
                    player.sendMessage(Component.text("Шахта с именем '" + name + "' уже существует! Используйте /automine edit " + name, NamedTextColor.RED));
                    return true;
                }
                menuListener.openNewMineMenu(player, name);
                return true;
            }

            if (sub.equals("edit") && args.size() == 2) {
                String name = args.get(1);
                if (!mineManager.exists(name)) {
                    player.sendMessage(Component.text("Шахта '" + name + "' не найдена!", NamedTextColor.RED));
                    return true;
                }
                menuListener.openEditMineMenu(player, name);
                return true;
            }

            if (sub.equals("reset") && args.size() == 2) {
                String name = args.get(1);
                if (!mineManager.exists(name)) {
                    player.sendMessage(Component.text("Шахта '" + name + "' не найдена!", NamedTextColor.RED));
                    return true;
                }
                mineManager.startMineCycle(name);
                player.sendMessage(Component.text("Шахта '" + name + "' принудительно обновлена!", NamedTextColor.GREEN));
                return true;
            }

            if (sub.equals("delete") && args.size() == 2) {
                String name = args.get(1);
                if (mineManager.deleteMine(name)) {
                    player.sendMessage(Component.text("Шахта '" + name + "' и её регион удалены!", NamedTextColor.GREEN));
                } else {
                    player.sendMessage(Component.text("Шахта '" + name + "' не найдена!", NamedTextColor.RED));
                }
                return true;
            }

            if (sub.equals("list")) {
                List<String> mines = mineManager.getAllMineNames();
                if (mines.isEmpty()) {
                    player.sendMessage(Component.text("Созданных автошахт пока нет.", NamedTextColor.YELLOW));
                    return true;
                }
                player.sendMessage(Component.text("=== Список автошахт ===", NamedTextColor.GOLD));
                for (String m : mines) {
                    int rem = mineManager.getRemainingTime(m);
                    player.sendMessage(Component.text(
                            String.format("• %s — обновление через %d:%02d", m, rem / 60, rem % 60),
                            NamedTextColor.AQUA
                    ));
                }
                return true;
            }

            sendHelp(player);
            return true;
        }

        return false;
    }

    private void sendHelp(Player player) {
        player.sendMessage(Component.text("Команды AutoMines:", NamedTextColor.YELLOW));
        player.sendMessage(Component.text("• /minewand — получить кирку выделения", NamedTextColor.GRAY));
        player.sendMessage(Component.text("• /automine new Name — создать автошахту", NamedTextColor.GRAY));
        player.sendMessage(Component.text("• /automine edit Name — редактировать шахту", NamedTextColor.GRAY));
        player.sendMessage(Component.text("• /automine reset Name — обновить шахту сейчас", NamedTextColor.GRAY));
        player.sendMessage(Component.text("• /automine delete Name — удалить шахту", NamedTextColor.GRAY));
        player.sendMessage(Component.text("• /automine list — список всех шахт", NamedTextColor.GRAY));
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String... rawArgs) {
        List<String> args = Arrays.asList(rawArgs);
        if (command.getName().equalsIgnoreCase("automine")) {
            if (args.size() == 1) {
                return List.of("new", "edit", "reset", "delete", "list").stream()
                        .filter(s -> s.startsWith(args.get(0).toLowerCase()))
                        .toList();
            }
            if (args.size() == 2) {
                String sub = args.get(0).toLowerCase();
                if (sub.equals("new")) return List.of("mine1");
                if (sub.equals("edit") || sub.equals("reset") || sub.equals("delete")) {
                    return mineManager.getAllMineNames().stream()
                            .filter(s -> s.startsWith(args.get(1).toLowerCase()))
                            .toList();
                }
            }
        }
        return List.of();
    }
}
