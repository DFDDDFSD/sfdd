package ru.vanilika.ranks;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class RankCommand implements TabExecutor {
    private final VanilikaRanks plugin;
    private final RankManager ranks;
    private final RanksMenu menu;

    RankCommand(VanilikaRanks plugin, RankManager ranks, RanksMenu menu) {
        this.plugin = plugin;
        this.ranks = ranks;
        this.menu = menu;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("ranks")) {
            if (sender instanceof Player player) menu.open(player);
            else VanilikaRanks.send(sender, "Команда только для игроков.");
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        boolean admin = sender.hasPermission(VanilikaRanks.ADMIN);
        switch (sub) {
            case "list" -> list(sender);
            case "daily" -> {
                if (sender instanceof Player player) VanilikaRanks.send(player, ranks.claimDaily(player));
            }
            case "info" -> info(sender, args, admin);
            case "set", "give" -> {
                if (!admin) return deny(sender);
                assign(sender, args, sub.equals("give"));
            }
            case "remove" -> {
                if (!admin) return deny(sender);
                OfflinePlayer target = args.length > 1 ? find(args[1]) : null;
                if (target == null) {
                    VanilikaRanks.send(sender, "<red>Игрок не найден (он должен был заходить на сервер).");
                    return true;
                }
                RankManager.Group current = ranks.groupOf(target.getUniqueId());
                if (current.locked && !(sender instanceof ConsoleCommandSender)) {
                    VanilikaRanks.send(sender, "<red>Этот ранг снимается только из консоли.");
                    return true;
                }
                ranks.removeRank(target.getUniqueId());
                VanilikaRanks.send(sender, "<green>Ранг снят, у игрока теперь «Игрок».");
            }
            case "reload" -> {
                if (!admin) return deny(sender);
                plugin.reloadConfig();
                String error = ranks.loadGroups();
                if (error == null) VanilikaRanks.send(sender, "<green>Ранги и настройки перезагружены. Рангов: " + ranks.groups.size());
                else VanilikaRanks.send(sender, "<red>Ошибка в ranks.yml, оставлены прежние ранги: " + error);
            }
            default -> {
                if (sender instanceof Player player && !admin) {
                    info(sender, new String[]{"info"}, false);
                    return true;
                }
                VanilikaRanks.send(sender, "<yellow>/rank list</yellow> <gray>- ранги");
                VanilikaRanks.send(sender, "<yellow>/rank info [игрок]</yellow> <gray>- ранг игрока");
                VanilikaRanks.send(sender, "<yellow>/rank give <игрок> <ранг> [дней]</yellow> <gray>- выдать купленный ранг (оплата)");
                VanilikaRanks.send(sender, "<yellow>/rank set <игрок> <ранг> [дней]</yellow> <gray>- выдать любой ранг");
                VanilikaRanks.send(sender, "<yellow>/rank remove <игрок></yellow> <gray>- снять ранг");
                VanilikaRanks.send(sender, "<yellow>/rank reload</yellow> <gray>- перечитать ranks.yml");
            }
        }
        return true;
    }

    private boolean deny(CommandSender sender) {
        VanilikaRanks.send(sender, "<red>Нет прав.");
        return true;
    }

    private OfflinePlayer find(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        return Bukkit.getOfflinePlayerIfCached(name);
    }

    private void list(CommandSender sender) {
        VanilikaRanks.send(sender, "Ранги (по возрастанию):");
        List<RankManager.Group> all = new ArrayList<>(ranks.groups.values());
        all.sort((a, b) -> Integer.compare(a.weight, b.weight));
        for (RankManager.Group g : all) {
            sender.sendMessage(VanilikaRanks.mm("<dark_gray>• <white>" + g.id + " <gray>(" + g.display + ", вес " + g.weight + ") " + g.prefix));
        }
    }

    private void info(CommandSender sender, String[] args, boolean admin) {
        OfflinePlayer target;
        if (args.length > 1) {
            if (!admin) {
                deny(sender);
                return;
            }
            target = find(args[1]);
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            VanilikaRanks.send(sender, "Укажите игрока: /rank info <игрок>");
            return;
        }
        if (target == null) {
            VanilikaRanks.send(sender, "<red>Игрок не найден.");
            return;
        }
        RankManager.Group group = ranks.groupOf(target.getUniqueId());
        RankManager.Member member = ranks.member(target.getUniqueId());
        VanilikaRanks.send(sender, "Ранг игрока <white>" + target.getName() + "</white>: " + group.prefix + "<gray>(" + group.id + ")"
                + (member != null && group != ranks.defaultGroup() ? " <gray>осталось: <white>" + ranks.describe(member) : ""));
    }

    private void assign(CommandSender sender, String[] args, boolean paid) {
        if (args.length < 3) {
            VanilikaRanks.send(sender, "<yellow>/rank " + (paid ? "give" : "set") + " <игрок> <ранг> [дней]");
            return;
        }
        OfflinePlayer target = find(args[1]);
        if (target == null) {
            VanilikaRanks.send(sender, "<red>Игрок не найден (он должен был заходить на сервер).");
            return;
        }
        RankManager.Group group = ranks.group(args[2]);
        if (group == null) {
            VanilikaRanks.send(sender, "<red>Нет такого ранга. Список: /rank list");
            return;
        }
        if (group.locked && !(sender instanceof ConsoleCommandSender)) {
            VanilikaRanks.send(sender, "<red>Этот ранг выдаётся только из консоли.");
            return;
        }
        if (paid && !group.sellable) {
            VanilikaRanks.send(sender, "<red>Этот ранг не продаётся. Для выдачи вручную используйте /rank set.");
            return;
        }
        long days = 0;
        if (args.length > 3) {
            try {
                days = Math.max(0, Long.parseLong(args[3]));
            } catch (NumberFormatException e) {
                VanilikaRanks.send(sender, "<red>Дни должны быть числом.");
                return;
            }
        }
        UUID id = target.getUniqueId();
        RankManager.Group current = ranks.groupOf(id);
        if (paid && current.weight > group.weight && !current.locked) {
            VanilikaRanks.send(sender, "<yellow>У игрока уже есть ранг выше (" + current.id + "). Покупка не выдана, используйте /rank set, если нужно.");
            return;
        }
        String name = target.getName() == null ? args[1] : target.getName();
        ranks.setRank(id, name, group, days, paid, paid);
        VanilikaRanks.send(sender, "<green>Игроку " + name + " выдан ранг " + group.id + (days > 0 ? " на " + days + " дн." : " навсегда") + ".");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        boolean admin = sender.hasPermission(VanilikaRanks.ADMIN);
        if (command.getName().equalsIgnoreCase("rank")) {
            if (args.length == 1) {
                out.addAll(List.of("list", "info", "daily"));
                if (admin) out.addAll(List.of("set", "give", "remove", "reload"));
            } else if (admin && args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
                for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            } else if (admin && args.length == 3 && (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("give"))) {
                out.addAll(ranks.groups.keySet());
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
