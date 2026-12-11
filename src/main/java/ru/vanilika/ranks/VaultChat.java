package ru.vanilika.ranks;

import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.permission.Permission;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

/** Префиксы и суффиксы для Vault. Значения только читаются из ranks.yml. */
final class VaultChat extends Chat {
    private final VanilikaRanks plugin;
    private final RankManager ranks;

    VaultChat(VanilikaRanks plugin, RankManager ranks, Permission perms) {
        super(perms);
        this.plugin = plugin;
        this.ranks = ranks;
    }

    private RankManager.Group groupOfName(String name) {
        OfflinePlayer p = Bukkit.getPlayerExact(name);
        if (p == null) p = Bukkit.getOfflinePlayerIfCached(name);
        return p == null ? ranks.defaultGroup() : ranks.groupOf(p.getUniqueId());
    }

    @Override
    public String getName() {
        return "VanilikaRanks";
    }

    @Override
    public boolean isEnabled() {
        return plugin.isEnabled();
    }

    @Override
    public String getPlayerPrefix(String world, String player) {
        return VanilikaRanks.legacy(groupOfName(player).prefix);
    }

    @Override
    public void setPlayerPrefix(String world, String player, String prefix) {
    }

    @Override
    public String getPlayerSuffix(String world, String player) {
        return VanilikaRanks.legacy(groupOfName(player).suffix);
    }

    @Override
    public void setPlayerSuffix(String world, String player, String suffix) {
    }

    @Override
    public String getGroupPrefix(String world, String group) {
        RankManager.Group g = ranks.group(group);
        return g == null ? "" : VanilikaRanks.legacy(g.prefix);
    }

    @Override
    public void setGroupPrefix(String world, String group, String prefix) {
    }

    @Override
    public String getGroupSuffix(String world, String group) {
        RankManager.Group g = ranks.group(group);
        return g == null ? "" : VanilikaRanks.legacy(g.suffix);
    }

    @Override
    public void setGroupSuffix(String world, String group, String suffix) {
    }

    @Override
    public int getPlayerInfoInteger(String world, String player, String node, int defaultValue) {
        return defaultValue;
    }

    @Override
    public void setPlayerInfoInteger(String world, String player, String node, int value) {
    }

    @Override
    public int getGroupInfoInteger(String world, String group, String node, int defaultValue) {
        return defaultValue;
    }

    @Override
    public void setGroupInfoInteger(String world, String group, String node, int value) {
    }

    @Override
    public double getPlayerInfoDouble(String world, String player, String node, double defaultValue) {
        return defaultValue;
    }

    @Override
    public void setPlayerInfoDouble(String world, String player, String node, double value) {
    }

    @Override
    public double getGroupInfoDouble(String world, String group, String node, double defaultValue) {
        return defaultValue;
    }

    @Override
    public void setGroupInfoDouble(String world, String group, String node, double value) {
    }

    @Override
    public boolean getPlayerInfoBoolean(String world, String player, String node, boolean defaultValue) {
        return defaultValue;
    }

    @Override
    public void setPlayerInfoBoolean(String world, String player, String node, boolean value) {
    }

    @Override
    public boolean getGroupInfoBoolean(String world, String group, String node, boolean defaultValue) {
        return defaultValue;
    }

    @Override
    public void setGroupInfoBoolean(String world, String group, String node, boolean value) {
    }

    @Override
    public String getPlayerInfoString(String world, String player, String node, String defaultValue) {
        return defaultValue;
    }

    @Override
    public void setPlayerInfoString(String world, String player, String node, String value) {
    }

    @Override
    public String getGroupInfoString(String world, String group, String node, String defaultValue) {
        return defaultValue;
    }

    @Override
    public void setGroupInfoString(String world, String group, String node, String value) {
    }
}
