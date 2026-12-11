package ru.vanilika.ranks;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

final class RanksListener implements Listener {
    private static final LegacyComponentSerializer PLAYER_COLORS = LegacyComponentSerializer.builder().character('&').hexColors().build();

    private final VanilikaRanks plugin;
    private final RankManager ranks;

    RanksListener(VanilikaRanks plugin, RankManager ranks) {
        this.plugin = plugin;
        this.ranks = ranks;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        ranks.apply(player);
        RankManager.Group group = ranks.groupOf(player.getUniqueId());
        if (group.joinMessage && plugin.getConfig().getBoolean("join-message.enabled", true)) {
            String text = plugin.getConfig().getString("join-message.format", "{prefix}{player}")
                    .replace("{prefix}", group.prefix).replace("{player}", player.getName());
            event.joinMessage(VanilikaRanks.mm(text));
        }
        if (ranks.canClaimDaily(player)) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    VanilikaRanks.send(player, "Ваша ежедневная награда ранга ждёт: <click:run_command:'/rank daily'><yellow><underlined>[Забрать]</underlined></yellow></click>");
                }
            }, 100L);
        }
    }

    /** Кулдауны команд по рангу (например, /fix). Начинаются при вводе команды. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (ranks.member(player.getUniqueId()) == null || player.hasPermission("vanilikaranks.cooldown.bypass")) return;
        String line = event.getMessage();
        if (line.length() < 2) return;
        String label = line.substring(1).split(" ", 2)[0].toLowerCase(java.util.Locale.ROOT);
        int colon = label.indexOf(':');
        if (colon >= 0) label = label.substring(colon + 1);
        Command command = Bukkit.getCommandMap().getCommand(label);
        String name = command == null ? label : command.getName().toLowerCase(java.util.Locale.ROOT);
        long seconds = ranks.cooldownSeconds(ranks.groupOf(player.getUniqueId()), name);
        if (seconds <= 0) return;
        // если команда недоступна, пусть её отклонит сам плагин: кулдаун не тратим
        if (command != null && !command.testPermissionSilent(player)) return;
        long left = ranks.cooldownLeft(player.getUniqueId(), name);
        if (left > 0) {
            event.setCancelled(true);
            VanilikaRanks.send(player, "<red>Команда /" + label + " будет доступна через <white>" + RankManager.duration(left) + "</white>.");
            return;
        }
        ranks.startCooldown(player.getUniqueId(), name, seconds);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        ranks.remove(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!plugin.getConfig().getBoolean("chat.enabled", true)) return;
        Player player = event.getPlayer();
        RankManager.Group group = ranks.groupOf(player.getUniqueId());
        boolean colors = player.hasPermission("vanilikaranks.chatcolor");
        String separator = plugin.getConfig().getString("chat.separator", " » ");
        event.renderer((source, name, message, viewer) -> {
            Component text = message;
            if (colors) text = PLAYER_COLORS.deserialize(PlainTextComponentSerializer.plainText().serialize(message));
            Component shown = group.nameColor == null ? name : name.color(group.nameColor);
            return Component.empty()
                    .append(VanilikaRanks.mm(group.prefix))
                    .append(shown)
                    .append(VanilikaRanks.mm(group.suffix))
                    .append(VanilikaRanks.mm(separator))
                    .append(text);
        });
    }
}
