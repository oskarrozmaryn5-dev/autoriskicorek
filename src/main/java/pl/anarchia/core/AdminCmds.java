package pl.anarchia.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.stream.Collectors;

public final class AdminCmds implements CommandExecutor, TabCompleter {
    public static final Set<String> NAMES = Set.of(
            "ban", "tempban", "unban", "mute", "tempmute", "unmute", "kick", "check",
            "heal", "feed", "god", "gm", "speed", "clear", "invsee", "endersee", "tphere",
            "broadcast", "clearchat");

    private final Core pl;

    public AdminCmds(Core pl) {
        this.pl = pl;
    }

    private boolean need(CommandSender s, String name) {
        if (s.hasPermission("anarchia.core.admin." + name)) return true;
        Msg.send(s, "&cNie masz uprawnien.");
        return false;
    }

    private static String by(CommandSender s) {
        return s instanceof Player p ? p.getName() : "Konsola";
    }

    private OfflinePlayer resolve(CommandSender s, String name) {
        Player on = Bukkit.getPlayerExact(name);
        if (on != null) return on;
        OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(name);
        if (off == null) Msg.send(s, "&cNie znaleziono gracza &f" + name + "&c (musial byc kiedys na serwerze).");
        return off;
    }

    private Player online(CommandSender s, String name) {
        Player t = Bukkit.getPlayerExact(name);
        if (t == null) Msg.send(s, "&cGracz &f" + name + " &cmusi byc online.");
        return t;
    }

    private static String fmt(long until) {
        return until <= 0 ? "permanentnie" : new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(until));
    }

    private static String reason(String[] a, int from) {
        return a.length > from ? String.join(" ", Arrays.copyOfRange(a, from, a.length)) : "Brak powodu";
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName().toLowerCase(Locale.ROOT);
        if (!need(s, n)) return true;
        switch (n) {
            case "ban" -> ban(s, a, false);
            case "tempban" -> ban(s, a, true);
            case "unban" -> unpunish(s, a, "bans", "Odbanowano");
            case "mute" -> mute(s, a, false);
            case "tempmute" -> mute(s, a, true);
            case "unmute" -> unpunish(s, a, "mutes", "Odciszono");
            case "kick" -> kick(s, a);
            case "check" -> check(s, a);
            case "heal" -> heal(s, a, true);
            case "feed" -> heal(s, a, false);
            case "god" -> god(s, a);
            case "gm" -> gm(s, a);
            case "speed" -> speed(s, a);
            case "clear" -> clearInv(s, a);
            case "invsee" -> see(s, a, false);
            case "endersee" -> see(s, a, true);
            case "tphere" -> tphere(s, a);
            case "broadcast" -> broadcast(s, a);
            case "clearchat" -> clearChat(s);
            default -> {
            }
        }
        return true;
    }

    // ---------- bany / muty ----------

    private void ban(CommandSender s, String[] a, boolean temp) {
        int min = temp ? 2 : 1;
        if (a.length < min) {
            Msg.send(s, temp ? "&cUzycie: /tempban <gracz> <czas, np. 30m/2h/7d> [powod]" : "&cUzycie: /ban <gracz> [powod]");
            return;
        }
        OfflinePlayer t = resolve(s, a[0]);
        if (t == null) return;
        long until = 0;
        int rIdx = 1;
        if (temp) {
            long d = Msg.parseDuration(a[1]);
            if (d <= 0) {
                Msg.send(s, "&cZly czas. Przyklad: &f30m&c, &f2h&c, &f7d&c.");
                return;
            }
            until = System.currentTimeMillis() + d;
            rIdx = 2;
        }
        String reason = reason(a, rIdx);
        String name = t.getName() == null ? a[0] : t.getName();
        pl.punish().add("bans", t.getUniqueId(), name, reason, by(s), until);
        Msg.send(s, "Zbanowano &c" + name + " &7(" + fmt(until) + "): &f" + reason);
        Player on = t.getPlayer();
        if (on != null) on.kick(Events.banScreen(pl.punish().ban(t.getUniqueId())));
    }

    private void mute(CommandSender s, String[] a, boolean temp) {
        int min = temp ? 2 : 1;
        if (a.length < min) {
            Msg.send(s, temp ? "&cUzycie: /tempmute <gracz> <czas> [powod]" : "&cUzycie: /mute <gracz> [powod]");
            return;
        }
        OfflinePlayer t = resolve(s, a[0]);
        if (t == null) return;
        long until = 0;
        int rIdx = 1;
        if (temp) {
            long d = Msg.parseDuration(a[1]);
            if (d <= 0) {
                Msg.send(s, "&cZly czas. Przyklad: &f30m&c, &f2h&c, &f7d&c.");
                return;
            }
            until = System.currentTimeMillis() + d;
            rIdx = 2;
        }
        String reason = reason(a, rIdx);
        String name = t.getName() == null ? a[0] : t.getName();
        pl.punish().add("mutes", t.getUniqueId(), name, reason, by(s), until);
        Msg.send(s, "Wyciszono &c" + name + " &7(" + fmt(until) + "): &f" + reason);
        Player on = t.getPlayer();
        if (on != null) Msg.send(on, "&cZostales wyciszony &7(" + fmt(until) + "): &f" + reason);
    }

    private void unpunish(CommandSender s, String[] a, String type, String okText) {
        if (a.length < 1) {
            Msg.send(s, "&cUzycie: /" + (type.equals("bans") ? "unban" : "unmute") + " <gracz>");
            return;
        }
        OfflinePlayer t = resolve(s, a[0]);
        if (t == null) return;
        if (pl.punish().remove(type, t.getUniqueId())) {
            Msg.send(s, okText + " &c" + (t.getName() == null ? a[0] : t.getName()) + "&7.");
            Player on = t.getPlayer();
            if (on != null && type.equals("mutes")) Msg.send(on, "&aMozesz znowu pisac na czacie.");
        } else {
            Msg.send(s, "&cTen gracz nie ma takiej kary.");
        }
    }

    private void kick(CommandSender s, String[] a) {
        if (a.length < 1) {
            Msg.send(s, "&cUzycie: /kick <gracz> [powod]");
            return;
        }
        Player t = online(s, a[0]);
        if (t == null) return;
        String reason = reason(a, 1);
        t.kick(Msg.c("&cZostales wyrzucony z serwera\n&7Powod: &f" + reason));
        Msg.send(s, "Wyrzucono &c" + t.getName() + "&7: &f" + reason);
    }

    private void check(CommandSender s, String[] a) {
        if (a.length < 1) {
            Msg.send(s, "&cUzycie: /check <gracz>");
            return;
        }
        OfflinePlayer t = resolve(s, a[0]);
        if (t == null) return;
        UUID id = t.getUniqueId();
        ConfigurationSection ban = pl.punish().ban(id);
        ConfigurationSection mute = pl.punish().mute(id);
        PlayerData d = pl.data(id);
        Msg.raw(s, "&8&m---------&r &cCheck: &f" + (t.getName() == null ? a[0] : t.getName()) + " &8&m---------");
        Msg.raw(s, "&7Ranga: &f" + d.rank() + "  &7Serca: &f" + d.hearts() + "  &7Online: &f" + t.isOnline());
        Msg.raw(s, "&7Ban: " + (ban == null ? "&anie" : "&ctak &7(" + fmt(ban.getLong("until")) + ", " + ban.getString("reason") + ", przez " + ban.getString("by") + ")"));
        Msg.raw(s, "&7Mute: " + (mute == null ? "&anie" : "&ctak &7(" + fmt(mute.getLong("until")) + ", " + mute.getString("reason") + ", przez " + mute.getString("by") + ")"));
    }

    // ---------- gracz ----------

    private Player targetOrSelf(CommandSender s, String[] a, int idx) {
        if (a.length > idx) return online(s, a[idx]);
        if (s instanceof Player p) return p;
        Msg.send(s, "&cPodaj gracza.");
        return null;
    }

    private void heal(CommandSender s, String[] a, boolean health) {
        Player t = targetOrSelf(s, a, 0);
        if (t == null) return;
        if (health) {
            AttributeInstance max = t.getAttribute(Attribute.MAX_HEALTH);
            t.setHealth(max == null ? 20.0 : max.getValue());
        }
        t.setFoodLevel(20);
        t.setSaturation(20f);
        Msg.send(s, (health ? "Uleczono &c" : "Nakarmiono &c") + t.getName() + "&7.");
    }

    private void god(CommandSender s, String[] a) {
        Player t = targetOrSelf(s, a, 0);
        if (t == null) return;
        boolean on = pl.toggleGod(t.getUniqueId());
        Msg.send(s, "God dla &c" + t.getName() + "&7: " + (on ? "&awlaczony" : "&cwylaczony"));
    }

    private void gm(CommandSender s, String[] a) {
        if (a.length < 1) {
            Msg.send(s, "&cUzycie: /gm <0|1|2|3|s|c|a|sp> [gracz]");
            return;
        }
        GameMode mode = switch (a[0].toLowerCase(Locale.ROOT)) {
            case "0", "s", "survival" -> GameMode.SURVIVAL;
            case "1", "c", "creative" -> GameMode.CREATIVE;
            case "2", "a", "adventure" -> GameMode.ADVENTURE;
            case "3", "sp", "spectator" -> GameMode.SPECTATOR;
            default -> null;
        };
        if (mode == null) {
            Msg.send(s, "&cNieznany tryb.");
            return;
        }
        Player t = targetOrSelf(s, a, 1);
        if (t == null) return;
        t.setGameMode(mode);
        Msg.send(s, "Tryb gry &c" + t.getName() + "&7: &f" + mode.name().toLowerCase(Locale.ROOT));
    }

    private void speed(CommandSender s, String[] a) {
        if (a.length < 1) {
            Msg.send(s, "&cUzycie: /speed <1-10> [gracz]");
            return;
        }
        int lvl;
        try {
            lvl = Math.max(1, Math.min(10, Integer.parseInt(a[0])));
        } catch (NumberFormatException e) {
            Msg.send(s, "&cPodaj liczbe 1-10.");
            return;
        }
        Player t = targetOrSelf(s, a, 1);
        if (t == null) return;
        float v = lvl / 10f;
        if (t.isFlying()) t.setFlySpeed(v);
        else t.setWalkSpeed(v);
        Msg.send(s, "Predkosc &c" + t.getName() + "&7: &f" + lvl);
    }

    private void clearInv(CommandSender s, String[] a) {
        Player t = targetOrSelf(s, a, 0);
        if (t == null) return;
        t.getInventory().clear();
        Msg.send(s, "Wyczyszczono ekwipunek &c" + t.getName() + "&7.");
    }

    private void see(CommandSender s, String[] a, boolean ender) {
        if (!(s instanceof Player p)) {
            Msg.send(s, "&cTa komenda jest tylko dla graczy.");
            return;
        }
        if (a.length < 1) {
            Msg.send(s, "&cUzycie: /" + (ender ? "endersee" : "invsee") + " <gracz>");
            return;
        }
        Player t = online(s, a[0]);
        if (t == null) return;
        p.openInventory(ender ? t.getEnderChest() : t.getInventory());
    }

    private void tphere(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            Msg.send(s, "&cTa komenda jest tylko dla graczy.");
            return;
        }
        if (a.length < 1) {
            Msg.send(s, "&cUzycie: /tphere <gracz>");
            return;
        }
        Player t = online(s, a[0]);
        if (t == null) return;
        t.teleportAsync(p.getLocation());
        Msg.send(s, "Przeteleportowano &c" + t.getName() + " &7do siebie.");
    }

    private void broadcast(CommandSender s, String[] a) {
        if (a.length < 1) {
            Msg.send(s, "&cUzycie: /broadcast <tresc>");
            return;
        }
        Bukkit.broadcast(Msg.c("&8[&cOgloszenie&8] &f" + String.join(" ", a)));
    }

    private void clearChat(CommandSender s) {
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.hasPermission("anarchia.core.admin.clearchat")) continue;
            for (int i = 0; i < 100; i++) o.sendMessage(Msg.c(" "));
        }
        Bukkit.broadcast(Msg.c("&7Czat zostal wyczyszczony przez &c" + by(s) + "&7."));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName().toLowerCase(Locale.ROOT);
        String cur = a[a.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        boolean playerArg = a.length == 1 && !n.equals("broadcast") && !n.equals("clearchat") && !n.equals("gm") && !n.equals("speed");
        if (playerArg || (a.length == 2 && (n.equals("gm") || n.equals("speed")))) {
            Bukkit.getOnlinePlayers().forEach(o -> out.add(o.getName()));
        } else if (a.length == 1 && n.equals("gm")) {
            out.addAll(List.of("survival", "creative", "adventure", "spectator"));
        }
        return out.stream().filter(x -> x.toLowerCase(Locale.ROOT).startsWith(cur)).sorted().collect(Collectors.toList());
    }
}
