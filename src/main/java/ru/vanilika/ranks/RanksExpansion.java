package ru.vanilika.ranks;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

/** Плейсхолдеры для TAB и других: %vranks_prefix%, %vranks_suffix%, %vranks_group%, %vranks_name%, %vranks_weight%. */
public final class RanksExpansion extends PlaceholderExpansion {
    private final VanilikaRanks plugin;
    private final RankManager ranks;

    public RanksExpansion(VanilikaRanks plugin, RankManager ranks) {
        this.plugin = plugin;
        this.ranks = ranks;
    }

    @Override
    public String getIdentifier() {
        return "vranks";
    }

    @Override
    public String getAuthor() {
        return "Vanilika";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) return "";
        RankManager.Group group = ranks.groupOf(player.getUniqueId());
        return switch (params.toLowerCase()) {
            case "prefix" -> VanilikaRanks.legacy(group.prefix);
            case "suffix" -> VanilikaRanks.legacy(group.suffix);
            case "group" -> group.id;
            case "name" -> group.display;
            case "weight" -> String.valueOf(group.weight);
            default -> null;
        };
    }
}
