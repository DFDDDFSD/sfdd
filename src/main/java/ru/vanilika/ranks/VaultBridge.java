package ru.vanilika.ranks;

import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.permission.Permission;
import org.bukkit.plugin.ServicePriority;

/** Регистрирует права и чат в Vault. Создаётся по имени класса из VanilikaRanks. */
public final class VaultBridge {
    private final VanilikaRanks plugin;
    private final RankManager ranks;

    public VaultBridge(VanilikaRanks plugin, RankManager ranks) {
        this.plugin = plugin;
        this.ranks = ranks;
    }

    public void register() {
        VaultPerm perm = new VaultPerm(plugin, ranks);
        plugin.getServer().getServicesManager().register(Permission.class, perm, plugin, ServicePriority.Highest);
        plugin.getServer().getServicesManager().register(Chat.class, new VaultChat(plugin, ranks, perm), plugin, ServicePriority.Highest);
    }
}
