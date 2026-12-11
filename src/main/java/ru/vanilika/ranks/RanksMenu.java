package ru.vanilika.ranks;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Меню /ranks: все ранги с ценами и возможностями. */
final class RanksMenu implements Listener {
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};

    private static final class Holder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final VanilikaRanks plugin;
    private final RankManager ranks;

    RanksMenu(VanilikaRanks plugin, RankManager ranks) {
        this.plugin = plugin;
        this.ranks = ranks;
    }

    void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Holder) player.closeInventory();
        }
    }

    private static ItemStack icon(Material material, String name, List<String> lore, boolean glow) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(VanilikaRanks.mm("<!italic>" + name));
        List<Component> lines = new ArrayList<>();
        for (String line : lore) lines.add(VanilikaRanks.mm("<!italic>" + line));
        meta.lore(lines);
        meta.addItemFlags(ItemFlag.values());
        if (glow) meta.setEnchantmentGlintOverride(true);
        stack.setItemMeta(meta);
        return stack;
    }

    void open(Player player) {
        Holder holder = new Holder();
        holder.inventory = Bukkit.createInventory(holder, 45, VanilikaRanks.mm("<gradient:#fbbf24:#f472b6><bold>Привилегии Vanilika</bold></gradient>"));
        fill(player, holder);
        player.openInventory(holder.inventory);
    }

    private List<RankManager.Group> shop() {
        List<RankManager.Group> list = new ArrayList<>();
        for (RankManager.Group g : ranks.groups.values()) if (g.sellable && g.price > 0) list.add(g);
        list.sort(Comparator.comparingInt(g -> g.weight));
        return list;
    }

    private void fill(Player player, Holder holder) {
        Inventory inv = holder.inventory;
        inv.clear();
        ItemStack filler = icon(Material.BLACK_STAINED_GLASS_PANE, "<gray> ", List.of(), false);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, filler);
        RankManager.Group mine = ranks.groupOf(player.getUniqueId());
        RankManager.Member member = ranks.member(player.getUniqueId());
        List<String> info = new ArrayList<>();
        info.add("<gray>Ваш ранг: " + (mine.prefix.isEmpty() ? "<white>" + mine.display : mine.prefix.trim()));
        if (member != null) info.add("<gray>Осталось: <white>" + ranks.describe(member));
        info.add("");
        info.add("<gray>Ранги только для удобства и красоты:");
        info.add("<gray>преимуществ в бою и экономике нет.");
        inv.setItem(4, icon(Material.NETHER_STAR, "<gradient:#fbbf24:#f472b6><bold>Ваш ранг</bold></gradient>", info, true));
        List<RankManager.Group> list = shop();
        for (int i = 0; i < list.size() && i < SLOTS.length; i++) {
            RankManager.Group g = list.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Цена: <gold>" + (long) g.price + " ₽</gold>");
            lore.add("");
            if (!g.inherit.isEmpty()) lore.add("<white>Включает всё из <yellow>" + displayOf(g.inherit.get(0)) + "</yellow>");
            for (String perk : g.perks) lore.add("<gray>• <white>" + perk);
            lore.add("");
            boolean current = mine == g;
            if (current) lore.add("<green>✔ Это ваш ранг");
            else if (member != null && mine.weight > g.weight) lore.add("<gray>У вас ранг выше");
            else lore.add("<yellow>▶ Нажмите, чтобы узнать, как купить");
            String title = g.prefix.isEmpty() ? "<white>" + g.display : g.prefix.trim();
            inv.setItem(SLOTS[i], icon(g.icon, title, lore, current));
        }
        List<String> daily = new ArrayList<>();
        if (member == null || mine.daily.isEmpty()) {
            daily.add("<gray>Начиная с ранга Hunter,");
            daily.add("<gray>вы получаете награду каждый день.");
        } else if (ranks.canClaimDaily(player)) {
            daily.add("<green>Награда готова!");
            daily.add("<yellow>▶ Нажмите, чтобы забрать");
        } else {
            daily.add("<gray>Сегодня награда уже получена.");
        }
        inv.setItem(40, icon(Material.CHEST_MINECART, "<gold><bold>Ежедневная награда</bold>", daily, member != null && ranks.canClaimDaily(player)));
    }

    private String displayOf(String id) {
        RankManager.Group g = ranks.group(id);
        return g == null ? id : g.display;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getSlot();
        if (slot == 40) {
            String message = ranks.claimDaily(player);
            player.sendActionBar(VanilikaRanks.mm(message));
            player.playSound(player.getLocation(), message.contains("green") ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_VILLAGER_NO, 0.8f, 1.3f);
            fill(player, holder);
            return;
        }
        for (int s : SLOTS) {
            if (s != slot) continue;
            String command = plugin.getConfig().getString("donate-command", "donate").toLowerCase(Locale.ROOT);
            Bukkit.getScheduler().runTask(plugin, () -> {
                player.closeInventory();
                player.performCommand(command);
            });
            return;
        }
    }
}
