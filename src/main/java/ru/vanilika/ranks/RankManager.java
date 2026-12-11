package ru.vanilika.ranks;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Ранги, права игроков, сроки и ежедневные награды. */
public final class RankManager {
    static final class Group {
        String id;
        String display;
        int weight;
        double price;
        Material icon = Material.PAPER;
        String prefix = "";
        String suffix = "";
        TextColor nameColor;
        boolean sellable;
        boolean locked;
        boolean joinMessage;
        List<String> inherit = new ArrayList<>();
        List<String> permissions = new ArrayList<>();
        List<String> perks = new ArrayList<>();
        List<String> onGet = new ArrayList<>();
        List<String> daily = new ArrayList<>();
        Map<String, Long> cooldowns = new HashMap<>();
    }

    static final class Member {
        String name = "?";
        String group;
        long expires;
        long lastDaily = Long.MIN_VALUE;
        Map<String, Long> cooldowns = new HashMap<>();
    }

    private final VanilikaRanks plugin;
    private final File playersFile;
    private final Object writeLock = new Object();
    final Map<String, Group> groups = new LinkedHashMap<>();
    private final Map<UUID, Member> members = new HashMap<>();
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();
    private Group defaultGroup;
    private boolean dirty;

    RankManager(VanilikaRanks plugin) throws IOException, InvalidConfigurationException {
        this.plugin = plugin;
        this.playersFile = new File(plugin.getDataFolder(), "players.yml");
        String error = loadGroups();
        if (error != null) throw new InvalidConfigurationException(error);
        if (playersFile.exists()) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(playersFile);
            ConfigurationSection section = yaml.getConfigurationSection("players");
            if (section != null) {
                for (String key : section.getKeys(false)) {
                    ConfigurationSection s = section.getConfigurationSection(key);
                    if (s == null) continue;
                    try {
                        UUID id = UUID.fromString(key);
                        Member m = new Member();
                        m.name = s.getString("name", "?");
                        m.group = s.getString("group");
                        m.expires = s.getLong("expires", 0);
                        m.lastDaily = s.getLong("daily", Long.MIN_VALUE);
                        ConfigurationSection cds = s.getConfigurationSection("cooldowns");
                        if (cds != null) for (String key : cds.getKeys(false)) m.cooldowns.put(key, cds.getLong(key));
                        if (m.group != null) members.put(id, m);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }
    }

    // ---------- загрузка рангов ----------

    /** Перечитывает ranks.yml; при ошибке остаются старые ранги. Возвращает ошибку или null. */
    String loadGroups() {
        File file = new File(plugin.getDataFolder(), "ranks.yml");
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().severe("ranks.yml не читается: " + e.getMessage());
            return e.getMessage();
        }
        ConfigurationSection root = yaml.getConfigurationSection("groups");
        if (root == null) return "В ranks.yml нет раздела groups.";
        Map<String, Group> loaded = new LinkedHashMap<>();
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            Group g = new Group();
            g.id = id.toLowerCase(Locale.ROOT);
            g.display = s.getString("display", id);
            g.weight = s.getInt("weight");
            g.price = s.getDouble("price");
            Material icon = Material.matchMaterial(s.getString("icon", "PAPER"));
            g.icon = icon == null ? Material.PAPER : icon;
            g.prefix = s.getString("prefix", "");
            g.suffix = s.getString("suffix", "");
            String color = s.getString("name-color");
            if (color != null) g.nameColor = TextColor.fromHexString(color);
            g.sellable = s.getBoolean("sellable");
            g.locked = s.getBoolean("locked");
            g.joinMessage = s.getBoolean("join-message");
            g.inherit = lower(s.getStringList("inherit"));
            g.permissions = lower(s.getStringList("permissions"));
            g.perks = s.getStringList("perks");
            g.onGet = s.getStringList("on-get-commands");
            g.daily = s.getStringList("daily-commands");
            ConfigurationSection cd = s.getConfigurationSection("cooldowns");
            if (cd != null) for (String key : cd.getKeys(false)) g.cooldowns.put(key.toLowerCase(Locale.ROOT), cd.getLong(key));
            loaded.put(g.id, g);
        }
        if (!loaded.containsKey("default")) {
            Group g = new Group();
            g.id = "default";
            g.display = "Игрок";
            loaded.put("default", g);
        }
        groups.clear();
        groups.putAll(loaded);
        defaultGroup = groups.get("default");
        for (Player player : Bukkit.getOnlinePlayers()) apply(player);
        return null;
    }

    private static List<String> lower(List<String> list) {
        List<String> out = new ArrayList<>();
        for (String s : list) out.add(s.toLowerCase(Locale.ROOT));
        return out;
    }

    Group defaultGroup() {
        return defaultGroup;
    }

    Group group(String id) {
        return id == null ? null : groups.get(id.toLowerCase(Locale.ROOT));
    }

    // ---------- ранг игрока ----------

    Member member(UUID id) {
        return members.get(id);
    }

    boolean expired(Member m) {
        return m.expires > 0 && m.expires <= System.currentTimeMillis();
    }

    Group groupOf(UUID id) {
        Member m = members.get(id);
        if (m == null || expired(m)) return defaultGroup;
        Group g = groups.get(m.group);
        return g == null ? defaultGroup : g;
    }

    // ---------- права ----------

    /** Итоговые права ранга вместе с правами "default" и родителей. */
    Map<String, Boolean> effective(Group group) {
        Map<String, Boolean> out = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        collect(defaultGroup, out, seen);
        if (group != defaultGroup) collect(group, out, seen);
        return out;
    }

    private void collect(Group group, Map<String, Boolean> out, Set<String> seen) {
        if (group == null || !seen.add(group.id)) return;
        for (String parent : group.inherit) collect(groups.get(parent), out, seen);
        for (String node : group.permissions) {
            boolean value = !node.startsWith("-");
            out.put(value ? node : node.substring(1), value);
        }
    }

    /** Есть ли право у ранга, включая подстановки узел.*. Для игроков не в сети. */
    boolean has(Group group, String node) {
        Map<String, Boolean> eff = effective(group);
        String n = node.toLowerCase(Locale.ROOT);
        Boolean exact = eff.get(n);
        if (exact != null) return exact;
        String cur = n;
        while (cur.contains(".")) {
            cur = cur.substring(0, cur.lastIndexOf('.'));
            Boolean wild = eff.get(cur + ".*");
            if (wild != null) return wild;
        }
        Boolean all = eff.get("*");
        return all != null && all;
    }

    void apply(Player player) {
        PermissionAttachment old = attachments.remove(player.getUniqueId());
        if (old != null) {
            try {
                player.removeAttachment(old);
            } catch (IllegalArgumentException ignored) {
            }
        }
        Group group = groupOf(player.getUniqueId());
        Map<String, Boolean> eff = effective(group);
        PermissionAttachment attachment = player.addAttachment(plugin);
        // сначала подстановки (узел.*), потом точные права поверх них
        for (Map.Entry<String, Boolean> entry : eff.entrySet()) {
            String node = entry.getKey();
            if (!node.equals("*") && !node.endsWith(".*")) continue;
            String prefix = node.equals("*") ? "" : node.substring(0, node.length() - 1);
            for (org.bukkit.permissions.Permission known : Bukkit.getPluginManager().getPermissions()) {
                if (known.getName().startsWith(prefix)) attachment.setPermission(known.getName(), entry.getValue());
            }
            attachment.setPermission(node, entry.getValue());
        }
        for (Map.Entry<String, Boolean> entry : eff.entrySet()) {
            String node = entry.getKey();
            if (node.equals("*") || node.endsWith(".*")) continue;
            attachment.setPermission(node, entry.getValue());
        }
        attachments.put(player.getUniqueId(), attachment);
        player.recalculatePermissions();
    }

    void remove(Player player) {
        PermissionAttachment attachment = attachments.remove(player.getUniqueId());
        if (attachment == null) return;
        try {
            player.removeAttachment(attachment);
        } catch (IllegalArgumentException ignored) {
        }
    }

    void removeAllAttachments() {
        for (Player player : Bukkit.getOnlinePlayers()) remove(player);
        attachments.clear();
    }

    // ---------- выдача и снятие ----------

    /** Выдаёт ранг. days <= 0 - навсегда. */
    void setRank(UUID id, String name, Group group, long days, boolean runCommands, boolean announce) {
        if (group == defaultGroup) {
            members.remove(id);
        } else {
            Member m = new Member();
            m.name = name;
            m.group = group.id;
            m.expires = days > 0 ? System.currentTimeMillis() + days * 86_400_000L : 0;
            Member old = members.get(id);
            if (old != null) {
                m.lastDaily = old.lastDaily;
                m.cooldowns.putAll(old.cooldowns);
            }
            members.put(id, m);
        }
        dirty = true;
        Player player = Bukkit.getPlayer(id);
        if (player != null) apply(player);
        if (group == defaultGroup) return;
        if (runCommands) {
            for (String command : group.onGet) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("%player%", name));
        }
        if (announce) {
            String text = plugin.getConfig().getString("purchase-broadcast", "")
                    .replace("{player}", name).replace("{prefix}", group.prefix);
            if (!text.isEmpty()) Bukkit.broadcast(VanilikaRanks.mm(text));
        }
    }

    void removeRank(UUID id) {
        if (members.remove(id) == null) return;
        dirty = true;
        Player player = Bukkit.getPlayer(id);
        if (player != null) apply(player);
    }

    String describe(Member m) {
        if (m == null) return "навсегда";
        if (m.expires <= 0) return "навсегда";
        long left = Math.max(0, m.expires - System.currentTimeMillis());
        long days = left / 86_400_000L;
        long hours = (left % 86_400_000L) / 3_600_000L;
        return days > 0 ? days + " д. " + hours + " ч." : hours + " ч.";
    }

    // ---------- ежедневная награда ----------

    private long today() {
        ZoneId zone;
        try {
            zone = ZoneId.of(plugin.getConfig().getString("timezone", "Europe/Moscow"));
        } catch (RuntimeException e) {
            zone = ZoneId.systemDefault();
        }
        return LocalDate.now(zone).toEpochDay();
    }

    boolean canClaimDaily(Player player) {
        Group group = groupOf(player.getUniqueId());
        Member m = members.get(player.getUniqueId());
        return m != null && !group.daily.isEmpty() && m.lastDaily != today();
    }

    /** Возвращает сообщение игроку. */
    String claimDaily(Player player) {
        Group group = groupOf(player.getUniqueId());
        Member m = members.get(player.getUniqueId());
        if (m == null || group.daily.isEmpty()) return "<red>Ваш ранг не даёт ежедневной награды.";
        long today = today();
        if (m.lastDaily == today) return "<red>Сегодня награда уже получена. Приходите завтра.";
        m.lastDaily = today;
        dirty = true;
        for (String command : group.daily) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("%player%", player.getName()));
        return "<green>Ежедневная награда ранга получена!";
    }

    // ---------- кулдауны команд ----------

    /** Кулдаун команды для ранга в секундах; ищется у ранга, затем у родителей. 0 - нет. */
    long cooldownSeconds(Group group, String command) {
        return cooldownSeconds(group, command, new HashSet<>());
    }

    private long cooldownSeconds(Group group, String command, Set<String> seen) {
        if (group == null || !seen.add(group.id)) return 0;
        Long own = group.cooldowns.get(command);
        if (own != null) return own;
        for (String parent : group.inherit) {
            long value = cooldownSeconds(groups.get(parent), command, seen);
            if (value > 0) return value;
        }
        return 0;
    }

    /** Сколько миллисекунд осталось ждать; 0 - можно. */
    long cooldownLeft(UUID id, String command) {
        Member m = members.get(id);
        if (m == null) return 0;
        Long until = m.cooldowns.get(command);
        return until == null ? 0 : Math.max(0, until - System.currentTimeMillis());
    }

    void startCooldown(UUID id, String command, long seconds) {
        Member m = members.get(id);
        if (m == null) return;
        m.cooldowns.put(command, System.currentTimeMillis() + seconds * 1000L);
        dirty = true;
    }

    static String duration(long millis) {
        long minutes = Math.max(1, (millis + 59_999) / 60_000);
        long days = minutes / 1440;
        long hours = (minutes % 1440) / 60;
        long mins = minutes % 60;
        StringBuilder out = new StringBuilder();
        if (days > 0) out.append(days).append(" д. ");
        if (hours > 0) out.append(hours).append(" ч. ");
        if (mins > 0 && days == 0) out.append(mins).append(" мин.");
        return out.toString().trim();
    }

    // ---------- сроки и сохранение ----------

    /** Раз в минуту: заканчивает истёкшие ранги. */
    void tick() {
        List<UUID> over = new ArrayList<>();
        for (Map.Entry<UUID, Member> entry : members.entrySet()) if (expired(entry.getValue())) over.add(entry.getKey());
        for (UUID id : over) {
            members.remove(id);
            dirty = true;
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                apply(player);
                VanilikaRanks.send(player, "<yellow>Срок вашего ранга закончился. Продлить: <white>/ranks");
            }
        }
        saveIfDirty();
    }

    void saveIfDirty() {
        if (dirty) save(false);
    }

    void save(boolean sync) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Member> entry : members.entrySet()) {
            String p = "players." + entry.getKey() + ".";
            Member m = entry.getValue();
            yaml.set(p + "name", m.name);
            yaml.set(p + "group", m.group);
            yaml.set(p + "expires", m.expires);
            yaml.set(p + "daily", m.lastDaily);
            long now = System.currentTimeMillis();
            for (Map.Entry<String, Long> cd : m.cooldowns.entrySet()) {
                if (cd.getValue() > now) yaml.set(p + "cooldowns." + cd.getKey(), cd.getValue());
            }
        }
        String text = yaml.saveToString();
        dirty = false;
        if (sync) write(text);
        else Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(text));
    }

    private void write(String text) {
        synchronized (writeLock) {
            try {
                Files.createDirectories(playersFile.toPath().getParent());
                File temp = new File(plugin.getDataFolder(), "players.yml.tmp");
                Files.writeString(temp.toPath(), text, StandardCharsets.UTF_8);
                Files.move(temp.toPath(), playersFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                plugin.getLogger().severe("Не удалось сохранить players.yml: " + e.getMessage());
            }
        }
    }
}
