package ru.vanilika.ranks;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public final class VanilikaRanks extends JavaPlugin {
    static final String BRAND = "<gradient:#fbbf24:#f472b6><bold>Привилегии</bold></gradient>";
    static final String ADMIN = "vanilikaranks.admin";
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('§').hexColors().useUnusualXRepeatedCharacterHexFormat().build();

    private RankManager ranks;
    private RanksMenu menu;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "ranks.yml").exists()) saveResource("ranks.yml", false);
        try {
            ranks = new RankManager(this);
        } catch (Exception e) {
            // повреждённый файл игроков не затираем: выключаемся
            getLogger().severe("Не удалось прочитать ranks.yml или players.yml, плагин выключен: " + e.getMessage());
            ranks = null;
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        menu = new RanksMenu(this, ranks);
        getServer().getPluginManager().registerEvents(menu, this);
        getServer().getPluginManager().registerEvents(new RanksListener(this, ranks), this);
        RankCommand command = new RankCommand(this, ranks, menu);
        for (String name : new String[]{"rank", "ranks"}) {
            getCommand(name).setExecutor(command);
            getCommand(name).setTabCompleter(command);
        }
        getServer().getScheduler().runTaskTimer(this, ranks::tick, 1200L, 1200L);
        getServer().getScheduler().runTaskTimer(this, ranks::saveIfDirty, 3000L, 3000L);
        // Vault и PlaceholderAPI подключаются по имени класса: если их нет, плагин всё равно работает
        if (getServer().getPluginManager().getPlugin("Vault") != null) hook("ru.vanilika.ranks.VaultBridge", "Vault");
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) hook("ru.vanilika.ranks.RanksExpansion", "PlaceholderAPI");
        for (org.bukkit.entity.Player player : getServer().getOnlinePlayers()) ranks.apply(player);
        getLogger().info("VanilikaRanks: рангов " + ranks.groups.size());
    }

    private void hook(String className, String name) {
        try {
            Class<?> type = Class.forName(className);
            Object instance = type.getConstructor(VanilikaRanks.class, RankManager.class).newInstance(this, ranks);
            type.getMethod("register").invoke(instance);
            getLogger().info("Подключено: " + name);
        } catch (Throwable e) {
            getLogger().warning("Не удалось подключить " + name + ": " + e);
        }
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);
        if (menu != null) menu.shutdown();
        if (ranks != null) {
            ranks.removeAllAttachments();
            ranks.save(true);
        }
    }

    RankManager ranks() {
        return ranks;
    }

    static Component mm(String text) {
        return MiniMessage.miniMessage().deserialize(text == null ? "" : text);
    }

    /** MiniMessage -> строка с §-цветами (для Vault и PlaceholderAPI). */
    static String legacy(String mini) {
        return LEGACY.serialize(mm(mini));
    }

    static void send(CommandSender to, String text) {
        to.sendMessage(mm(BRAND + " <dark_gray>»</dark_gray> <gray>" + text));
    }
}
