package pl.anarchia.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.chat.ChatRenderer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.configuration.ConfigurationSection;
import net.kyori.adventure.text.Component;
import java.text.SimpleDateFormat;
import java.util.Date;
import org.bukkit.event.player.*;

public final class Events implements Listener {
    private final Core pl;

    public Events(Core pl) {
        this.pl = pl;
    }

    public static Component banScreen(ConfigurationSection b) {
        long until = b.getLong("until", 0);
        String when = until <= 0 ? "permanentnie" : "do " + new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(until));
        return Msg.c("&cJestes zbanowany na tym serwerze\n&7Powod: &f" + b.getString("reason", "Brak powodu")
                + "\n&7Kara: &f" + when + "\n&7Nadal: &f" + b.getString("by", "?"));
    }

    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        ConfigurationSection b = pl.punish().ban(e.getUniqueId());
        if (b != null) e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, banScreen(b));
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && pl.isGod(p.getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        PlayerData d = pl.data(p.getUniqueId());
        pl.applyHearts(p);
        pl.applyRankTab(p);
        pl.touch(p);

        boolean silent = false;
        if (d.y().getBoolean("vanish", false) && p.hasPermission("anarchia.core.vanish")) {
            pl.setVanish(p, true);
            silent = true;
        }
        pl.applyVanishFor(p);

        e.joinMessage(null);
        if (!silent) pl.announce("&8[&a+&8] &7" + p.getName());

        if (!p.hasPlayedBefore()) {
            for (String line : pl.getConfig().getStringList("info.poradnik")) Msg.raw(p, line);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        Trade.cancelFor(p);
        boolean silent = pl.isVanished(p);
        e.quitMessage(null);
        if (!silent) pl.announce("&8[&c-&8] &7" + p.getName());
        pl.forget(p);
        pl.store().unload(p.getUniqueId());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(pl, () -> pl.applyHearts(p), 1L);
    }

    @EventHandler
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        ConfigurationSection mute = pl.punish().mute(p.getUniqueId());
        if (mute != null) {
            e.setCancelled(true);
            long until = mute.getLong("until", 0);
            String when = until <= 0 ? "permanentnie" : "do " + new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(until));
            Msg.send(p, "&cJestes wyciszony (" + when + "): &f" + mute.getString("reason", "Brak powodu"));
            return;
        }
        e.viewers().removeIf(v -> v instanceof Player o
                && !o.equals(p)
                && pl.data(o.getUniqueId()).ignores(p.getUniqueId()));

        final String prefix = pl.rankPrefix(pl.effectiveRank(p));
        e.renderer(ChatRenderer.viewerUnaware((src, name, msg) ->
                Msg.c(prefix + src.getName() + "&8: &f").append(msg)));

        Bukkit.getScheduler().runTask(pl, () -> pl.touch(p));
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (e.getTo() == null) return;
        if (e.getFrom().getBlockX() == e.getTo().getBlockX()
                && e.getFrom().getBlockY() == e.getTo().getBlockY()
                && e.getFrom().getBlockZ() == e.getTo().getBlockZ()) return;
        pl.touch(e.getPlayer());
    }

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent e) {
        pl.touch(e.getPlayer());
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getInventory().getHolder() instanceof Trade.Holder th) {
            th.trade().click(e, th.sideA());
            return;
        }
        if (!(e.getInventory().getHolder() instanceof Gui g)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getInventory()) return;
        String action = g.actions().get(e.getRawSlot());
        if (action != null) pl.handleGui(p, action);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Trade.Holder th && e.getPlayer() instanceof Player p) {
            th.trade().cancel("&cWymiana anulowana.", p);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Trade.Holder th) {
            th.trade().drag(e);
            return;
        }
        if (e.getInventory().getHolder() instanceof Gui) e.setCancelled(true);
    }
}
