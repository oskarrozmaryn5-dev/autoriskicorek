package pl.anarchia.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class Core extends JavaPlugin {
    private static Core instance;
    private DataStore store;
    private Punish punish;
    private Reports reports;
    private final Set<UUID> god = ConcurrentHashMap.newKeySet();
    private YamlConfiguration kitsCfg;
    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();
    private final Set<UUID> afk = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastActivity = new ConcurrentHashMap<>();

    public static Core get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        File kf = new File(getDataFolder(), "kits.yml");
        if (!kf.exists()) saveResource("kits.yml", false);
        kitsCfg = YamlConfiguration.loadConfiguration(kf);
        store = new DataStore(getDataFolder());
        punish = new Punish(this);
        reports = new Reports(this);

        Cmds cmds = new Cmds(this);
        AdminCmds admin = new AdminCmds(this);
        for (String name : getDescription().getCommands().keySet()) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                if (AdminCmds.NAMES.contains(name)) {
                    pc.setExecutor(admin);
                    pc.setTabCompleter(admin);
                } else {
                    pc.setExecutor(cmds);
                    pc.setTabCompleter(cmds);
                }
            }
        }
        getServer().getPluginManager().registerEvents(new Events(this), this);
        getServer().getScheduler().runTaskTimer(this, this::afkTick, 400L, 400L);
        getLogger().info("anarchia-autorskicore wlaczony.");
    }

    @Override
    public void onDisable() {
        Trade.cancelAll();
        if (store != null) store.saveAll();
    }

    public PlayerData data(UUID id) {
        return store.get(id);
    }

    public DataStore store() {
        return store;
    }

    public Punish punish() {
        return punish;
    }

    public Reports reports() {
        return reports;
    }

    /** Wiadomosc do wszystkich administratorow online (uprawnienie anarchia.core.staff). */
    public void notifyStaff(String msg) {
        Component c = Msg.c(msg);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.hasPermission("anarchia.core.staff")) o.sendMessage(c);
        }
        getLogger().info(org.bukkit.ChatColor.stripColor(msg.replaceAll("&[0-9a-fk-or]", "")));
    }

    public static boolean needsRepair(ItemStack it) {
        if (it == null || it.getType().isAir()) return false;
        return it.getItemMeta() instanceof Damageable d && d.hasDamage();
    }

    public static boolean repairItem(ItemStack it) {
        if (!needsRepair(it)) return false;
        ItemMeta m = it.getItemMeta();
        ((Damageable) m).setDamage(0);
        it.setItemMeta(m);
        return true;
    }

    public void openKowal(Player p) {
        Material mat = Material.matchMaterial(getConfig().getString("kowal.cost-material", "IRON_INGOT"));
        if (mat == null) mat = Material.IRON_INGOT;
        int hand = getConfig().getInt("kowal.hand-cost", 4);
        int all = getConfig().getInt("kowal.all-cost", 12);
        Gui g = new Gui(27, "&cKowal");
        g.set(11, Msg.item(Material.ANVIL, "&7Napraw przedmiot w rece",
                "&7Koszt: &f" + hand + "x " + mat.name(), "&8Kliknij, aby naprawic"), "kowal:hand");
        g.set(15, Msg.item(Material.SMITHING_TABLE, "&7Napraw caly ekwipunek",
                "&7Koszt: &f" + all + "x " + mat.name(), "&8Kliknij, aby naprawic"), "kowal:all");
        p.openInventory(g.getInventory());
    }

    public boolean isGod(UUID id) {
        return god.contains(id);
    }

    /** @return true jesli god zostal wlaczony */
    public boolean toggleGod(UUID id) {
        if (god.remove(id)) return false;
        god.add(id);
        return true;
    }

    // ---------- teleportacja z odliczaniem ----------

    public void teleport(Player p, Location to, String okMsg) {
        int delay = getConfig().getInt("tp.delay", 3);
        if (delay <= 0 || p.hasPermission("anarchia.core.tp.bypass")) {
            p.teleportAsync(to);
            Msg.send(p, okMsg);
            return;
        }
        Location start = p.getLocation().clone();
        Msg.send(p, "Teleportacja za &c" + delay + "s&7. Nie ruszaj sie!");
        new BukkitRunnable() {
            int left = delay;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }
                Location now = p.getLocation();
                if (now.getWorld() != start.getWorld() || now.distanceSquared(start) > 0.25) {
                    Msg.send(p, "&cTeleportacja przerwana.");
                    cancel();
                    return;
                }
                if (--left <= 0) {
                    cancel();
                    p.teleportAsync(to);
                    Msg.send(p, okMsg);
                }
            }
        }.runTaskTimer(this, 20L, 20L);
    }

    // ---------- vanish ----------

    public boolean isVanished(Player p) {
        return vanished.contains(p.getUniqueId());
    }

    public void setVanish(Player p, boolean on) {
        if (on) vanished.add(p.getUniqueId());
        else vanished.remove(p.getUniqueId());
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p)) continue;
            if (on && !o.hasPermission("anarchia.core.vanish.see")) o.hidePlayer(this, p);
            else o.showPlayer(this, p);
        }
        data(p.getUniqueId()).y().set("vanish", on);
        applyRankTab(p);
    }

    public void applyVanishFor(Player joined) {
        for (UUID v : vanished) {
            Player vp = Bukkit.getPlayer(v);
            if (vp != null && !vp.equals(joined) && !joined.hasPermission("anarchia.core.vanish.see")) {
                joined.hidePlayer(this, vp);
            }
        }
    }

    // ---------- AFK ----------

    public boolean isAfk(Player p) {
        return afk.contains(p.getUniqueId());
    }

    public void setAfk(Player p, boolean on) {
        boolean was = afk.contains(p.getUniqueId());
        if (on && !was) {
            afk.add(p.getUniqueId());
            if (!isVanished(p)) announce("&7" + p.getName() + " jest teraz &cAFK&7.");
        } else if (!on && was) {
            afk.remove(p.getUniqueId());
            if (!isVanished(p)) announce("&7" + p.getName() + " &awrocil&7 z AFK.");
        }
    }

    public void touch(Player p) {
        lastActivity.put(p.getUniqueId(), System.currentTimeMillis());
        if (afk.contains(p.getUniqueId())) setAfk(p, false);
    }

    private void afkTick() {
        long limit = getConfig().getLong("afk.minutes", 5) * 60_000L;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (afk.contains(p.getUniqueId())) continue;
            long last = lastActivity.getOrDefault(p.getUniqueId(), now);
            if (now - last > limit) setAfk(p, true);
        }
    }

    public void forget(Player p) {
        vanished.remove(p.getUniqueId());
        god.remove(p.getUniqueId());
        afk.remove(p.getUniqueId());
        lastActivity.remove(p.getUniqueId());
    }

    /** Wysyla komunikat do graczy, ktorzy nie wylaczyli powiadomien (settings). */
    public void announce(String msg) {
        Component c = Msg.c(msg);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (data(o.getUniqueId()).flag("join")) o.sendMessage(c);
        }
    }

    // ---------- serca ----------

    public void applyHearts(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        if (a != null) a.setBaseValue(20.0 + 2.0 * data(p.getUniqueId()).hearts());
    }

    // ---------- rangi ----------

    public String rankPrefix(String rank) {
        return getConfig().getString("ranks." + rank + ".prefix", "&7");
    }

    public Set<String> rankIds() {
        ConfigurationSection s = getConfig().getConfigurationSection("ranks");
        return s == null ? Set.of() : s.getKeys(false);
    }

    /** Ranga widoczna dla innych: pod vanishem pokazuje sie ranga z config (vanish.display-rank), potem wraca. */
    public String effectiveRank(Player p) {
        if (isVanished(p)) return getConfig().getString("vanish.display-rank", "gracz");
        return data(p.getUniqueId()).rank();
    }

    public void applyRankTab(Player p) {
        String prefix = rankPrefix(effectiveRank(p));
        p.playerListName(Msg.c(prefix + p.getName()));
    }

    // ---------- zestawy ----------

    public Set<String> kitKeys() {
        ConfigurationSection s = kitsCfg.getConfigurationSection("kits");
        return s == null ? Set.of() : s.getKeys(false);
    }

    public ConfigurationSection kit(String key) {
        return kitsCfg.getConfigurationSection("kits." + key);
    }

    /** @return null jesli odebrano, w przeciwnym razie powod odmowy */
    public String claimKit(Player p, String key) {
        ConfigurationSection k = kit(key);
        if (k == null) return "&cNie ma takiego zestawu.";
        String perm = k.getString("permission", "");
        if (!perm.isEmpty() && !p.hasPermission(perm)) return "&cNie masz dostepu do tego zestawu.";
        long cd = k.getLong("cooldown", 0);
        PlayerData d = data(p.getUniqueId());
        long last = d.kitUsed(key);
        long now = System.currentTimeMillis();
        if (cd < 0 && last > 0) return "&cTen zestaw mozna odebrac tylko raz.";
        if (cd > 0 && now - last < cd * 1000L) {
            return "&cNastepny raz odbierzesz za &f" + Msg.time((cd * 1000L - (now - last)) / 1000L) + "&c.";
        }
        for (String s : k.getStringList("items")) {
            String[] parts = s.split(":");
            Material m = Material.matchMaterial(parts[0]);
            if (m == null) continue;
            int amount = 1;
            if (parts.length > 1) {
                try {
                    amount = Math.max(1, Integer.parseInt(parts[1].trim()));
                } catch (NumberFormatException ignored) {
                }
            }
            Map<Integer, ItemStack> left = p.getInventory().addItem(new ItemStack(m, amount));
            for (ItemStack rest : left.values()) p.getWorld().dropItem(p.getLocation(), rest);
        }
        d.setKitUsed(key, now);
        d.save();
        return null;
    }

    public void openKits(Player p) {
        Gui g = new Gui(27, "&cZestawy");
        int slot = 0;
        for (String key : kitKeys()) {
            if (slot >= 27) break;
            ConfigurationSection k = kit(key);
            Material icon = Material.matchMaterial(k.getString("icon", "CHEST"));
            if (icon == null) icon = Material.CHEST;
            long cd = k.getLong("cooldown", 0);
            long last = data(p.getUniqueId()).kitUsed(key);
            String status;
            if (cd < 0 && last > 0) status = "&cJuz odebrany";
            else if (cd > 0 && System.currentTimeMillis() - last < cd * 1000L)
                status = "&cZa " + Msg.time((cd * 1000L - (System.currentTimeMillis() - last)) / 1000L);
            else status = "&aKliknij, aby odebrac";
            g.set(slot++, Msg.item(icon, k.getString("name", key), status), "kit:" + key);
        }
        p.openInventory(g.getInventory());
    }

    // ---------- ustawienia ----------

    public void openSettings(Player p) {
        PlayerData d = data(p.getUniqueId());
        Gui g = new Gui(27, "&cUstawienia");
        g.set(11, Msg.item(Material.PAPER, "&7Prywatne wiadomosci: " + onOff(d.flag("msg")), "&8Kliknij, aby zmienic"), "toggle:msg");
        g.set(13, Msg.item(Material.ENDER_PEARL, "&7Prosby o teleportacje: " + onOff(d.flag("tpa")), "&8Kliknij, aby zmienic"), "toggle:tpa");
        g.set(15, Msg.item(Material.OAK_SIGN, "&7Komunikaty wejsc/AFK: " + onOff(d.flag("join")), "&8Kliknij, aby zmienic"), "toggle:join");
        p.openInventory(g.getInventory());
    }

    private static String onOff(boolean b) {
        return b ? "&aWL" : "&cWYL";
    }

    // ---------- sklep z sercami ----------

    public void openHeartShop(Player p) {
        PlayerData d = data(p.getUniqueId());
        int max = getConfig().getInt("hearts.max-extra", 10);
        Material mat = Material.matchMaterial(getConfig().getString("hearts.cost-material", "DIAMOND"));
        if (mat == null) mat = Material.DIAMOND;
        int amt = getConfig().getInt("hearts.cost-amount", 8);
        Gui g = new Gui(27, "&cSklep z sercami");
        g.set(13, Msg.item(Material.NETHER_STAR, "&cKup dodatkowe serce",
                "&7Koszt: &f" + amt + "x " + mat.name(),
                "&7Masz: &f" + d.hearts() + "&7/&f" + max,
                "&8Kliknij, aby kupic"), "buy_heart");
        p.openInventory(g.getInventory());
    }

    public void handleGui(Player p, String action) {
        if (action.startsWith("kit:")) {
            String res = claimKit(p, action.substring(4));
            if (res != null) Msg.send(p, res);
            else Msg.send(p, "Odebrano zestaw.");
            openKits(p);
        } else if (action.startsWith("toggle:")) {
            String key = action.substring(7);
            PlayerData d = data(p.getUniqueId());
            d.setFlag(key, !d.flag(key));
            d.save();
            openSettings(p);
        } else if (action.startsWith("kowal:")) {
            boolean all = action.equals("kowal:all");
            Material mat = Material.matchMaterial(getConfig().getString("kowal.cost-material", "IRON_INGOT"));
            if (mat == null) mat = Material.IRON_INGOT;
            int cost = getConfig().getInt(all ? "kowal.all-cost" : "kowal.hand-cost", all ? 12 : 4);
            boolean need = false;
            if (all) {
                for (ItemStack it : p.getInventory().getContents()) if (needsRepair(it)) need = true;
                for (ItemStack it : p.getInventory().getArmorContents()) if (needsRepair(it)) need = true;
            } else {
                need = needsRepair(p.getInventory().getItemInMainHand());
            }
            if (!need) {
                Msg.send(p, "&cNie ma nic do naprawienia.");
                return;
            }
            if (!p.getInventory().containsAtLeast(new ItemStack(mat), cost)) {
                Msg.send(p, "&cPotrzebujesz &f" + cost + "x " + mat.name() + "&c.");
                return;
            }
            p.getInventory().removeItem(new ItemStack(mat, cost));
            int fixed = 0;
            if (all) {
                for (ItemStack it : p.getInventory().getContents()) if (repairItem(it)) fixed++;
                for (ItemStack it : p.getInventory().getArmorContents()) if (repairItem(it)) fixed++;
            } else if (repairItem(p.getInventory().getItemInMainHand())) {
                fixed = 1;
            }
            Msg.send(p, "Kowal naprawil przedmiotow: &c" + fixed + "&7.");
        } else if (action.equals("buy_heart")) {
            PlayerData d = data(p.getUniqueId());
            int max = getConfig().getInt("hearts.max-extra", 10);
            Material mat = Material.matchMaterial(getConfig().getString("hearts.cost-material", "DIAMOND"));
            if (mat == null) mat = Material.DIAMOND;
            int amt = getConfig().getInt("hearts.cost-amount", 8);
            if (d.hearts() >= max) {
                Msg.send(p, "&cMasz juz maksymalna liczbe dodatkowych serc.");
                return;
            }
            if (!p.getInventory().containsAtLeast(new ItemStack(mat), amt)) {
                Msg.send(p, "&cPotrzebujesz &f" + amt + "x " + mat.name() + "&c.");
                return;
            }
            p.getInventory().removeItem(new ItemStack(mat, amt));
            d.setHearts(d.hearts() + 1);
            d.save();
            applyHearts(p);
            Msg.send(p, "Kupiono serce! Masz &c" + d.hearts() + " &7dodatkowych.");
            openHeartShop(p);
        }
    }
}
