package pl.anarchia.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;

import java.util.*;
import java.util.stream.Collectors;

public final class Cmds implements CommandExecutor, TabCompleter {
    private record Req(UUID from, long expires) {}

    private final Core pl;
    private final Map<UUID, UUID> lastMsg = new HashMap<>();
    private final Map<UUID, Req> tpaReqs = new HashMap<>();
    private final Map<UUID, Long> repairCd = new HashMap<>();
    private final Map<String, Long> supportCd = new HashMap<>();

    public Cmds(Core pl) {
        this.pl = pl;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName().toLowerCase(Locale.ROOT);
        switch (n) {
            case "pomoc", "poradnik", "zmiany", "discord", "rangi" -> info(s, n);
            case "wersja" -> Msg.send(s, "anarchia-autorskicore &cv" + pl.getDescription().getVersion()
                    + " &7(Paper " + Bukkit.getMinecraftVersion() + ")");
            case "ranga" -> rank(s, a);
            case "serca" -> hearts(s, a);
            default -> {
                if (!(s instanceof Player p)) {
                    Msg.send(s, "&cTa komenda jest tylko dla graczy.");
                    return true;
                }
                player(p, n, a);
            }
        }
        return true;
    }

    private void player(Player p, String n, String[] a) {
        switch (n) {
            case "home" -> home(p, a);
            case "sethome" -> setHome(p, a);
            case "delhome" -> delHome(p, a);
            case "domki" -> listHomes(p);
            case "tpa" -> tpa(p, a);
            case "tpaccept" -> tpAccept(p);
            case "tpdeny" -> tpDeny(p);
            case "spawn" -> spawn(p);
            case "setspawn" -> setSpawn(p);
            case "tp" -> tp(p, a);
            case "msg" -> msg(p, a);
            case "reply" -> reply(p, a);
            case "ignoruj" -> ignore(p, a);
            case "kosz" -> trash(p);
            case "kowadlo" -> anvil(p);
            case "repair" -> repair(p, false);
            case "repairall" -> repair(p, true);
            case "fly" -> fly(p);
            case "gamma" -> gamma(p);
            case "vanish" -> vanish(p);
            case "afk" -> pl.setAfk(p, !pl.isAfk(p));
            case "zestawy" -> kits(p, a);
            case "settings" -> pl.openSettings(p);
            case "statystyki" -> stats(p, a);
            case "topka" -> top(p, a);
            case "sklepzaserca" -> pl.openHeartShop(p);
            case "kowal" -> pl.openKowal(p);
            case "wymiana" -> {
                if (a.length < 1) Msg.send(p, "&cUzycie: /wymiana <gracz>");
                else Trade.request(pl, p, a[0]);
            }
            case "report" -> report(p, a);
            case "helpop" -> helpop(p, a);
            case "reports" -> reports(p, a);
            default -> Msg.send(p, "&cNieznana komenda.");
        }
    }

    private boolean need(CommandSender s, String perm) {
        if (s.hasPermission(perm)) return true;
        Msg.send(s, "&cNie masz uprawnien.");
        return false;
    }

    // ---------- info ----------

    private void info(CommandSender s, String key) {
        List<String> lines = pl.getConfig().getStringList("info." + key);
        if (lines.isEmpty()) {
            Msg.send(s, "&7Brak tresci. Uzupelnij &cinfo." + key + " &7w config.yml.");
            return;
        }
        for (String l : lines) Msg.raw(s, l);
    }

    // ---------- domki ----------

    private static String clean(String s) {
        String r = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        if (r.length() > 16) r = r.substring(0, 16);
        return r.isEmpty() ? "dom" : r;
    }

    private int homeLimit(Player p) {
        int lim = pl.getConfig().getInt("homes.default-limit", 3);
        for (int i = pl.getConfig().getInt("homes.max-limit-permissions", 20); i > lim; i--) {
            if (p.hasPermission("anarchia.core.homes." + i)) return i;
        }
        return lim;
    }

    private void setHome(Player p, String[] a) {
        String name = clean(a.length > 0 ? a[0] : "dom");
        PlayerData d = pl.data(p.getUniqueId());
        int limit = homeLimit(p);
        if (!d.homeNames().contains(name) && d.homeNames().size() >= limit) {
            Msg.send(p, "&cOsiagnieto limit domkow (&f" + limit + "&c).");
            return;
        }
        d.setHome(name, p.getLocation());
        d.save();
        Msg.send(p, "Ustawiono domek &c" + name + "&7.");
    }

    private void delHome(Player p, String[] a) {
        if (a.length == 0) {
            Msg.send(p, "&cUzycie: /delhome <nazwa>");
            return;
        }
        String name = clean(a[0]);
        PlayerData d = pl.data(p.getUniqueId());
        if (d.home(name) == null) {
            Msg.send(p, "&cNie masz domku o nazwie &f" + name + "&c.");
            return;
        }
        d.delHome(name);
        d.save();
        Msg.send(p, "Usunieto domek &c" + name + "&7.");
    }

    private void listHomes(Player p) {
        Set<String> names = pl.data(p.getUniqueId()).homeNames();
        if (names.isEmpty()) {
            Msg.send(p, "&7Nie masz domkow. Ustaw pierwszy: &c/sethome");
            return;
        }
        Msg.send(p, "Domki (&c" + names.size() + "&7/&c" + homeLimit(p) + "&7): &f" + String.join("&7, &f", names));
    }

    private void home(Player p, String[] a) {
        PlayerData d = pl.data(p.getUniqueId());
        Set<String> names = d.homeNames();
        if (names.isEmpty()) {
            Msg.send(p, "&7Nie masz domkow. Ustaw pierwszy: &c/sethome");
            return;
        }
        String name;
        if (a.length > 0) name = clean(a[0]);
        else if (names.size() == 1) name = names.iterator().next();
        else {
            listHomes(p);
            return;
        }
        Location l = d.home(name);
        if (l == null || l.getWorld() == null) {
            Msg.send(p, "&cNie masz domku o nazwie &f" + name + "&c.");
            return;
        }
        pl.teleport(p, l, "Teleportowano do domku &c" + name + "&7.");
    }

    // ---------- tpa ----------

    private void tpa(Player p, String[] a) {
        if (a.length == 0) {
            Msg.send(p, "&cUzycie: /tpa <gracz>");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null || !p.canSee(t) || t.equals(p)) {
            Msg.send(p, "&cNie znaleziono takiego gracza.");
            return;
        }
        PlayerData td = pl.data(t.getUniqueId());
        if (td.ignores(p.getUniqueId()) || (!td.flag("tpa") && !p.hasPermission("anarchia.core.msg.bypass"))) {
            Msg.send(p, "&cTen gracz nie przyjmuje prosb o teleportacje.");
            return;
        }
        long timeout = pl.getConfig().getLong("tp.request-timeout", 60) * 1000L;
        tpaReqs.put(t.getUniqueId(), new Req(p.getUniqueId(), System.currentTimeMillis() + timeout));
        Msg.send(p, "Wyslano prosbe do &c" + t.getName() + "&7.");
        Msg.send(t, "&c" + p.getName() + " &7chce sie do Ciebie teleportowac. &a/tpaccept &7lub &c/tpdeny");
    }

    private Player takeRequest(Player target) {
        Req r = tpaReqs.remove(target.getUniqueId());
        if (r == null || r.expires() < System.currentTimeMillis()) {
            Msg.send(target, "&cNie masz aktywnych prosb o teleportacje.");
            return null;
        }
        Player from = Bukkit.getPlayer(r.from());
        if (from == null) {
            Msg.send(target, "&cGracz wyszedl z serwera.");
            return null;
        }
        return from;
    }

    private void tpAccept(Player p) {
        Player from = takeRequest(p);
        if (from == null) return;
        Msg.send(p, "Zaakceptowano prosbe &c" + from.getName() + "&7.");
        pl.teleport(from, p.getLocation(), "Teleportowano do &c" + p.getName() + "&7.");
    }

    private void tpDeny(Player p) {
        Player from = takeRequest(p);
        if (from == null) return;
        Msg.send(p, "Odrzucono prosbe.");
        Msg.send(from, "&c" + p.getName() + " &7odrzucil Twoja prosbe.");
    }

    // ---------- spawn / tp ----------

    private void spawn(Player p) {
        Location l = pl.getConfig().getLocation("spawn");
        if (l == null) l = p.getWorld().getSpawnLocation();
        pl.teleport(p, l, "Teleportowano na spawn.");
    }

    private void setSpawn(Player p) {
        if (!need(p, "anarchia.core.setspawn")) return;
        pl.getConfig().set("spawn", p.getLocation());
        pl.saveConfig();
        Msg.send(p, "Ustawiono spawn.");
    }

    private boolean onCd(Player p, String key, int sec) {
        String k = key + p.getUniqueId();
        long now = System.currentTimeMillis();
        Long last = supportCd.get(k);
        if (last != null && now - last < sec * 1000L) {
            Msg.send(p, "&cPoczekaj jeszcze &f" + Msg.time((sec * 1000L - (now - last)) / 1000L) + "&c.");
            return true;
        }
        supportCd.put(k, now);
        return false;
    }

    private void report(Player p, String[] a) {
        if (a.length < 2) {
            Msg.send(p, "&cUzycie: /report <gracz> <powod>");
            return;
        }
        Player on = Bukkit.getPlayerExact(a[0]);
        OfflinePlayer off = on != null ? on : Bukkit.getOfflinePlayerIfCached(a[0]);
        if (off == null || off.getName() == null) {
            Msg.send(p, "&cNie znaleziono takiego gracza.");
            return;
        }
        if (onCd(p, "report", 60)) return;
        String reason = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
        pl.reports().add(p.getName(), off.getName(), reason);
        pl.notifyStaff("&8[&cReport&8] &f" + p.getName() + " &7-> &f" + off.getName() + "&7: &f" + reason);
        Msg.send(p, "Zgloszenie zostalo wyslane do administracji.");
    }

    private void helpop(Player p, String[] a) {
        if (a.length < 1) {
            Msg.send(p, "&cUzycie: /helpop <wiadomosc>");
            return;
        }
        if (onCd(p, "helpop", 30)) return;
        String text = String.join(" ", a);
        boolean anyStaff = Bukkit.getOnlinePlayers().stream().anyMatch(o -> o.hasPermission("anarchia.core.staff"));
        pl.notifyStaff("&8[&bHelpOp&8] &f" + p.getName() + "&8: &7" + text);
        Msg.send(p, anyStaff ? "Wiadomosc wyslana do administracji." : "&cAktualnie nie ma administracji online. Sprobuj pozniej lub uzyj &f/report&c.");
    }

    private void reports(Player p, String[] a) {
        if (!need(p, "anarchia.core.staff")) return;
        if (a.length > 0 && a[0].equalsIgnoreCase("clear")) {
            pl.reports().clear();
            Msg.send(p, "Wyczyszczono liste zgloszen.");
            return;
        }
        List<String> last = pl.reports().last(10);
        if (last.isEmpty()) {
            Msg.send(p, "&7Brak zgloszen.");
            return;
        }
        Msg.raw(p, "&8&m---------&r &cOstatnie zgloszenia &8&m---------");
        for (String line : last) {
            String[] x = line.split("\\|", 4);
            if (x.length < 4) continue;
            Msg.raw(p, "&8" + x[0] + " &f" + x[1] + " &7-> &f" + x[2] + "&7: &f" + x[3]);
        }
    }

    private static double coord(String s, double cur) {
        if (s.startsWith("~")) return cur + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0);
        return Double.parseDouble(s);
    }

    private void tp(Player p, String[] a) {
        if (!need(p, "anarchia.core.tp")) return;
        if (a.length == 1) {
            Player t = Bukkit.getPlayerExact(a[0]);
            if (t == null) {
                Msg.send(p, "&cNie znaleziono gracza.");
                return;
            }
            p.teleportAsync(t.getLocation());
            Msg.send(p, "Teleportowano do &c" + t.getName() + "&7.");
        } else if (a.length == 2) {
            Player x = Bukkit.getPlayerExact(a[0]);
            Player y = Bukkit.getPlayerExact(a[1]);
            if (x == null || y == null) {
                Msg.send(p, "&cNie znaleziono gracza.");
                return;
            }
            x.teleportAsync(y.getLocation());
            Msg.send(p, "Teleportowano &c" + x.getName() + " &7do &c" + y.getName() + "&7.");
        } else if (a.length == 3) {
            try {
                Location l = p.getLocation();
                l.setX(coord(a[0], l.getX()));
                l.setY(coord(a[1], l.getY()));
                l.setZ(coord(a[2], l.getZ()));
                p.teleportAsync(l);
                Msg.send(p, "Teleportowano na wspolrzedne.");
            } catch (NumberFormatException e) {
                Msg.send(p, "&cZle wspolrzedne.");
            }
        } else {
            Msg.send(p, "&cUzycie: /tp <gracz> [gracz]  lub  /tp <x> <y> <z>");
        }
    }

    // ---------- wiadomosci ----------

    private void msg(Player p, String[] a) {
        if (a.length < 2) {
            Msg.send(p, "&cUzycie: /msg <gracz> <wiadomosc>");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null || !p.canSee(t)) {
            Msg.send(p, "&cNie znaleziono takiego gracza.");
            return;
        }
        sendMsg(p, t, String.join(" ", Arrays.copyOfRange(a, 1, a.length)));
    }

    private void reply(Player p, String[] a) {
        if (a.length == 0) {
            Msg.send(p, "&cUzycie: /r <wiadomosc>");
            return;
        }
        UUID last = lastMsg.get(p.getUniqueId());
        Player t = last == null ? null : Bukkit.getPlayer(last);
        if (t == null || !p.canSee(t)) {
            Msg.send(p, "&cNie masz komu odpowiedziec.");
            return;
        }
        sendMsg(p, t, String.join(" ", a));
    }

    private void sendMsg(Player from, Player to, String text) {
        if (pl.punish().mute(from.getUniqueId()) != null) {
            Msg.send(from, "&cJestes wyciszony i nie mozesz pisac wiadomosci.");
            return;
        }
        PlayerData td = pl.data(to.getUniqueId());
        boolean bypass = from.hasPermission("anarchia.core.msg.bypass");
        if (!bypass && (td.ignores(from.getUniqueId()) || !td.flag("msg"))) {
            Msg.send(from, "&cTen gracz nie przyjmuje wiadomosci.");
            return;
        }
        if (pl.data(from.getUniqueId()).ignores(to.getUniqueId())) {
            Msg.send(from, "&cIgnorujesz tego gracza.");
            return;
        }
        Msg.raw(from, "&8[&7ty &8-> &c" + to.getName() + "&8] &f" + text);
        Msg.raw(to, "&8[&c" + from.getName() + " &8-> &7ty&8] &f" + text);
        lastMsg.put(from.getUniqueId(), to.getUniqueId());
        lastMsg.put(to.getUniqueId(), from.getUniqueId());
    }

    private void ignore(Player p, String[] a) {
        if (a.length == 0) {
            Msg.send(p, "&cUzycie: /ignoruj <gracz>");
            return;
        }
        OfflinePlayer t = Bukkit.getOfflinePlayerIfCached(a[0]);
        if (t == null || t.getUniqueId().equals(p.getUniqueId())) {
            Msg.send(p, "&cNie znaleziono takiego gracza.");
            return;
        }
        PlayerData d = pl.data(p.getUniqueId());
        boolean added = d.toggleIgnore(t.getUniqueId());
        d.save();
        Msg.send(p, added ? "Ignorujesz teraz &c" + a[0] + "&7." : "Przestales ignorowac &c" + a[0] + "&7.");
    }

    // ---------- narzedzia ----------

    private void trash(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, Msg.c("&cKosz"));
        p.openInventory(inv);
    }

    private void anvil(Player p) {
        if (!need(p, "anarchia.core.kowadlo")) return;
        p.openAnvil(null, true);
    }

    private boolean repairItem(ItemStack it) {
        if (it == null || it.getType().isAir()) return false;
        ItemMeta m = it.getItemMeta();
        if (m instanceof Damageable d && d.hasDamage()) {
            d.setDamage(0);
            it.setItemMeta(m);
            return true;
        }
        return false;
    }

    private void repair(Player p, boolean all) {
        if (!need(p, all ? "anarchia.core.repairall" : "anarchia.core.repair")) return;
        long cd = pl.getConfig().getLong("repair.cooldown", 60) * 1000L;
        long now = System.currentTimeMillis();
        Long last = repairCd.get(p.getUniqueId());
        if (cd > 0 && last != null && now - last < cd && !p.hasPermission("anarchia.core.tp.bypass")) {
            Msg.send(p, "&cNaprawisz ponownie za &f" + Msg.time((cd - (now - last)) / 1000L) + "&c.");
            return;
        }
        int fixed = 0;
        if (all) {
            for (ItemStack it : p.getInventory().getContents()) if (repairItem(it)) fixed++;
            for (ItemStack it : p.getInventory().getArmorContents()) if (repairItem(it)) fixed++;
        } else if (repairItem(p.getInventory().getItemInMainHand())) {
            fixed = 1;
        }
        if (fixed == 0) {
            Msg.send(p, "&cNie ma nic do naprawienia.");
            return;
        }
        repairCd.put(p.getUniqueId(), now);
        Msg.send(p, "Naprawiono przedmiotow: &c" + fixed + "&7.");
    }

    private void fly(Player p) {
        if (!need(p, "anarchia.core.fly")) return;
        boolean on = !p.getAllowFlight();
        p.setAllowFlight(on);
        if (!on) p.setFlying(false);
        Msg.send(p, "Latanie: " + (on ? "&awlaczone" : "&cwylaczone"));
    }

    private void gamma(Player p) {
        if (!need(p, "anarchia.core.gamma")) return;
        if (p.hasPotionEffect(PotionEffectType.NIGHT_VISION)) {
            p.removePotionEffect(PotionEffectType.NIGHT_VISION);
            Msg.send(p, "Gamma: &cwylaczona");
        } else {
            p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION, 0, false, false, false));
            Msg.send(p, "Gamma: &awlaczona");
        }
    }

    private void vanish(Player p) {
        if (!need(p, "anarchia.core.vanish")) return;
        boolean on = !pl.isVanished(p);
        pl.setVanish(p, on);
        pl.data(p.getUniqueId()).save();
        Msg.send(p, "Vanish: " + (on ? "&awlaczony" : "&cwylaczony"));
    }

    private void kits(Player p, String[] a) {
        if (a.length == 0) {
            pl.openKits(p);
            return;
        }
        String res = pl.claimKit(p, a[0].toLowerCase(Locale.ROOT));
        Msg.send(p, res == null ? "Odebrano zestaw." : res);
    }

    // ---------- rangi / serca (takze z konsoli) ----------

    private void rank(CommandSender s, String[] a) {
        if (!need(s, "anarchia.core.rank")) return;
        if (a.length < 2) {
            Msg.send(s, "&cUzycie: /ranga <gracz> <ranga>  &7(dostepne: " + String.join(", ", pl.rankIds()) + ")");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        String r = a[1].toLowerCase(Locale.ROOT);
        if (t == null) {
            Msg.send(s, "&cGracz musi byc online.");
            return;
        }
        if (!pl.rankIds().contains(r)) {
            Msg.send(s, "&cNie ma takiej rangi. Dostepne: &f" + String.join(", ", pl.rankIds()));
            return;
        }
        PlayerData d = pl.data(t.getUniqueId());
        d.setRank(r);
        d.save();
        pl.applyRankTab(t);
        Msg.send(s, "Nadano range &c" + r + " &7graczowi &c" + t.getName() + "&7.");
        Msg.send(t, "Otrzymales range &c" + r + "&7.");
    }

    private void hearts(CommandSender s, String[] a) {
        if (!need(s, "anarchia.core.serca")) return;
        if (a.length < 2) {
            Msg.send(s, "&cUzycie: /serca <gracz> <ilosc dodatkowych serc>");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null) {
            Msg.send(s, "&cGracz musi byc online.");
            return;
        }
        int v;
        try {
            v = Math.max(0, Math.min(40, Integer.parseInt(a[1])));
        } catch (NumberFormatException e) {
            Msg.send(s, "&cPodaj liczbe.");
            return;
        }
        PlayerData d = pl.data(t.getUniqueId());
        d.setHearts(v);
        d.save();
        pl.applyHearts(t);
        Msg.send(s, "Ustawiono &c" + v + " &7dodatkowych serc graczowi &c" + t.getName() + "&7.");
    }

    // ---------- statystyki ----------

    private static Statistic timeStat() {
        try {
            return Statistic.valueOf("PLAY_ONE_MINUTE");
        } catch (IllegalArgumentException e) {
            return Statistic.valueOf("PLAY_TIME");
        }
    }

    private void stats(Player p, String[] a) {
        OfflinePlayer t = p;
        if (a.length > 0) {
            t = Bukkit.getOfflinePlayerIfCached(a[0]);
            if (t == null) {
                Msg.send(p, "&cNie znaleziono takiego gracza.");
                return;
            }
        }
        int kills = t.getStatistic(Statistic.PLAYER_KILLS);
        int deaths = t.getStatistic(Statistic.DEATHS);
        int mobs = t.getStatistic(Statistic.MOB_KILLS);
        long sec = t.getStatistic(timeStat()) / 20L;
        double kdr = deaths == 0 ? kills : (double) kills / deaths;
        Msg.raw(p, "&8&m---------&r &cStatystyki: &f" + (t.getName() == null ? "?" : t.getName()) + " &8&m---------");
        Msg.raw(p, "&7Zabojstwa: &f" + kills + "  &7Zgony: &f" + deaths + "  &7K/D: &f" + String.format(Locale.US, "%.2f", kdr));
        Msg.raw(p, "&7Zabite moby: &f" + mobs);
        Msg.raw(p, "&7Czas gry: &f" + Msg.time(sec));
        Msg.raw(p, "&7Dodatkowe serca: &f" + pl.data(t.getUniqueId()).hearts());
    }

    private void top(Player p, String[] a) {
        String mode = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "zabojstwa";
        Statistic st = switch (mode) {
            case "zgony" -> Statistic.DEATHS;
            case "czas" -> timeStat();
            default -> Statistic.PLAYER_KILLS;
        };
        List<OfflinePlayer> list = new ArrayList<>(Arrays.asList(Bukkit.getOfflinePlayers()));
        list.sort((x, y) -> Integer.compare(y.getStatistic(st), x.getStatistic(st)));
        Msg.raw(p, "&8&m---------&r &cTopka: &f" + mode + " &8&m---------");
        int i = 1;
        for (OfflinePlayer o : list) {
            if (i > 10) break;
            int v = o.getStatistic(st);
            String val = st == timeStat() ? Msg.time(v / 20L) : String.valueOf(v);
            Msg.raw(p, "&c" + i + ". &f" + (o.getName() == null ? "?" : o.getName()) + " &8- &7" + val);
            i++;
        }
    }

    // ---------- tab ----------

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName().toLowerCase(Locale.ROOT);
        String cur = a[a.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            switch (n) {
                case "home", "delhome" -> {
                    if (s instanceof Player p) out.addAll(pl.data(p.getUniqueId()).homeNames());
                }
                case "zestawy" -> out.addAll(pl.kitKeys());
                case "tpa", "tp", "msg", "ignoruj", "statystyki", "ranga", "serca", "wymiana", "report" ->
                        Bukkit.getOnlinePlayers().forEach(o -> out.add(o.getName()));
                case "topka" -> out.addAll(List.of("zabojstwa", "zgony", "czas"));
                default -> {
                }
            }
        } else if (a.length == 2 && n.equals("ranga")) {
            out.addAll(pl.rankIds());
        } else if (a.length == 2 && n.equals("tp")) {
            Bukkit.getOnlinePlayers().forEach(o -> out.add(o.getName()));
        }
        return out.stream().filter(x -> x.toLowerCase(Locale.ROOT).startsWith(cur)).sorted().collect(Collectors.toList());
    }
}
