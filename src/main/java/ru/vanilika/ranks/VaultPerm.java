package ru.vanilika.ranks;

import net.milkbowl.vault.permission.Permission;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.UUID;

/** Права и группы для Vault (так их видят Essentials, TAB и другие плагины). */
final class VaultPerm extends Permission {
    private final VanilikaRanks plugin;
    private final RankManager ranks;

    VaultPerm(VanilikaRanks plugin, RankManager ranks) {
        this.plugin = plugin;
        this.ranks = ranks;
    }

    private OfflinePlayer player(String name) {
        Player online = Bukkit.getPlayerExact(name);
        return online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
    }

    private RankManager.Group groupOfName(String name) {
        OfflinePlayer p = player(name);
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
    public boolean hasSuperPermsCompat() {
        return true;
    }

    @Override
    public boolean playerHas(String world, String player, String permission) {
        Player online = Bukkit.getPlayerExact(player);
        if (online != null) return online.hasPermission(permission);
        return ranks.has(groupOfName(player), permission);
    }

    @Override
    public boolean playerAdd(String world, String player, String permission) {
        return false;
    }

    @Override
    public boolean playerRemove(String world, String player, String permission) {
        return false;
    }

    @Override
    public boolean groupHas(String world, String group, String permission) {
        RankManager.Group g = ranks.group(group);
        return g != null && ranks.has(g, permission);
    }

    @Override
    public boolean groupAdd(String world, String group, String permission) {
        return false;
    }

    @Override
    public boolean groupRemove(String world, String group, String permission) {
        return false;
    }

    @Override
    public boolean playerInGroup(String world, String player, String group) {
        return groupOfName(player).id.equalsIgnoreCase(group);
    }

    @Override
    public boolean playerAddGroup(String world, String player, String group) {
        OfflinePlayer p = player(player);
        RankManager.Group g = ranks.group(group);
        if (p == null || g == null || g.locked) return false;
        ranks.setRank(p.getUniqueId(), player, g, 0, false, false);
        return true;
    }

    @Override
    public boolean playerRemoveGroup(String world, String player, String group) {
        OfflinePlayer p = player(player);
        if (p == null || !ranks.groupOf(p.getUniqueId()).id.equalsIgnoreCase(group)) return false;
        UUID id = p.getUniqueId();
        ranks.removeRank(id);
        return true;
    }

    @Override
    public String[] getPlayerGroups(String world, String player) {
        return new String[]{groupOfName(player).id};
    }

    @Override
    public String getPrimaryGroup(String world, String player) {
        return groupOfName(player).id;
    }

    @Override
    public String[] getGroups() {
        return ranks.groups.keySet().toArray(new String[0]);
    }

    @Override
    public boolean hasGroupSupport() {
        return true;
    }
}
