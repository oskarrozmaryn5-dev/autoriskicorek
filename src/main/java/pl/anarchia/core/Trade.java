package pl.anarchia.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * Bezpieczna wymiana miedzy graczami (/wymiana).
 * Kazdy gracz widzi swoje przedmioty po lewej (kolumny 1-4), oferte partnera po prawej (6-9).
 * Zmiana oferty zdejmuje akceptacje obu stron. Wymiana dochodzi do skutku, gdy oboje zaakceptuja.
 */
public final class Trade {
    private static final Map<UUID, Trade> ACTIVE = new HashMap<>();
    private static final Map<UUID, UUID> REQUESTS = new HashMap<>(); // cel -> proszacy

    public static final class Holder implements InventoryHolder {
        private final Trade trade;
        private final boolean sideA;
        private Inventory inv;

        Holder(Trade trade, boolean sideA) {
            this.trade = trade;
            this.sideA = sideA;
        }

        public Trade trade() {
            return trade;
        }

        public boolean sideA() {
            return sideA;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final Core pl;
    private final Player a, b;
    private final Inventory invA, invB;
    private final ItemStack[] offerA = new ItemStack[24];
    private final ItemStack[] offerB = new ItemStack[24];
    private boolean readyA, readyB, done;

    private Trade(Core pl, Player a, Player b) {
        this.pl = pl;
        this.a = a;
        this.b = b;
        Holder ha = new Holder(this, true);
        Holder hb = new Holder(this, false);
        invA = Bukkit.createInventory(ha, 54, Msg.c("&cWymiana: &f" + b.getName()));
        invB = Bukkit.createInventory(hb, 54, Msg.c("&cWymiana: &f" + a.getName()));
        ha.inv = invA;
        hb.inv = invB;
        for (int r = 0; r < 6; r++) {
            invA.setItem(r * 9 + 4, Msg.item(Material.GRAY_STAINED_GLASS_PANE, " "));
            invB.setItem(r * 9 + 4, Msg.item(Material.GRAY_STAINED_GLASS_PANE, " "));
        }
        buttons();
    }

    private static boolean isOwn(int slot) {
        return slot >= 0 && slot < 54 && slot % 9 < 4;
    }

    private static int display(int slot) {
        return (slot / 9) * 9 + 5 + (slot % 9);
    }

    // ---------- prosby ----------

    public static void request(Core pl, Player from, String targetName) {
        Player to = Bukkit.getPlayerExact(targetName);
        if (to == null || !from.canSee(to) || to.equals(from)) {
            Msg.send(from, "&cNie znaleziono takiego gracza.");
            return;
        }
        if (ACTIVE.containsKey(from.getUniqueId()) || ACTIVE.containsKey(to.getUniqueId())) {
            Msg.send(from, "&cJedno z Was jest juz w trakcie wymiany.");
            return;
        }
        if (pl.data(to.getUniqueId()).ignores(from.getUniqueId())) {
            Msg.send(from, "&cTen gracz nie przyjmuje wymian.");
            return;
        }
        // jesli ten gracz juz wyslal prosbe do mnie - zaczynamy wymiane
        if (to.getUniqueId().equals(REQUESTS.get(from.getUniqueId()))) {
            REQUESTS.remove(from.getUniqueId());
            Trade t = new Trade(pl, to, from);
            ACTIVE.put(to.getUniqueId(), t);
            ACTIVE.put(from.getUniqueId(), t);
            to.openInventory(t.invA);
            from.openInventory(t.invB);
            return;
        }
        REQUESTS.put(to.getUniqueId(), from.getUniqueId());
        Bukkit.getScheduler().runTaskLater(pl, () -> REQUESTS.remove(to.getUniqueId(), from.getUniqueId()), 1200L);
        Msg.send(from, "Wyslano prosbe o wymiane do &c" + to.getName() + "&7 (wazna 60s).");
        Msg.send(to, "&c" + from.getName() + " &7chce sie z Toba wymienic. Wpisz &a/wymiana " + from.getName() + " &7aby zaakceptowac.");
    }

    // ---------- zdarzenia z okna ----------

    public void click(InventoryClickEvent e, boolean sideA) {
        if (done) {
            e.setCancelled(true);
            return;
        }
        InventoryAction act = e.getAction();
        if (e.isShiftClick() || act == InventoryAction.COLLECT_TO_CURSOR || act == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            e.setCancelled(true);
            return;
        }
        boolean top = e.getClickedInventory() != null && e.getClickedInventory() == e.getInventory();
        if (top) {
            int slot = e.getRawSlot();
            if (slot == 4) {
                e.setCancelled(true);
                toggleReady(sideA);
                return;
            }
            if (!isOwn(slot)) {
                e.setCancelled(true);
                return;
            }
        }
        later();
    }

    public void drag(InventoryDragEvent e) {
        if (done) {
            e.setCancelled(true);
            return;
        }
        for (int s : e.getRawSlots()) {
            if (s < 54 && !isOwn(s)) {
                e.setCancelled(true);
                return;
            }
        }
        later();
    }

    private void later() {
        Bukkit.getScheduler().runTask(pl, this::sync);
    }

    // ---------- synchronizacja ----------

    private void sync() {
        if (done) return;
        boolean changed = copy(true);
        changed |= copy(false);
        if (changed) {
            readyA = false;
            readyB = false;
        }
        buttons();
    }

    private boolean copy(boolean sideA) {
        Inventory own = sideA ? invA : invB;
        Inventory other = sideA ? invB : invA;
        ItemStack[] snap = sideA ? offerA : offerB;
        boolean changed = false;
        int i = 0;
        for (int s = 0; s < 54; s++) {
            if (!isOwn(s)) continue;
            ItemStack it = own.getItem(s);
            ItemStack cl = it == null ? null : it.clone();
            if (!Objects.equals(snap[i], cl)) {
                changed = true;
                snap[i] = cl;
            }
            other.setItem(display(s), cl == null ? null : cl.clone());
            i++;
        }
        return changed;
    }

    private static ItemStack btn(boolean ready) {
        return ready
                ? Msg.item(Material.LIME_CONCRETE, "&aZaakceptowano", "&7Kliknij, aby cofnac")
                : Msg.item(Material.RED_CONCRETE, "&cKliknij, aby zaakceptowac", "&7Obie strony musza zaakceptowac");
    }

    private static ItemStack partnerBtn(boolean ready) {
        return ready
                ? Msg.item(Material.LIME_STAINED_GLASS_PANE, "&aPartner zaakceptowal")
                : Msg.item(Material.RED_STAINED_GLASS_PANE, "&cPartner nie zaakceptowal");
    }

    private void buttons() {
        invA.setItem(4, btn(readyA));
        invA.setItem(13, partnerBtn(readyB));
        invB.setItem(4, btn(readyB));
        invB.setItem(13, partnerBtn(readyA));
    }

    private void toggleReady(boolean sideA) {
        if (sideA) readyA = !readyA;
        else readyB = !readyB;
        buttons();
        if (readyA && readyB) complete();
    }

    // ---------- zakonczenie ----------

    private List<ItemStack> take(Inventory inv) {
        List<ItemStack> out = new ArrayList<>();
        for (int s = 0; s < 54; s++) {
            if (!isOwn(s)) continue;
            ItemStack it = inv.getItem(s);
            if (it != null && !it.getType().isAir()) out.add(it.clone());
            inv.setItem(s, null);
        }
        return out;
    }

    private static void give(Player p, List<ItemStack> items) {
        for (ItemStack it : items) {
            for (ItemStack rest : p.getInventory().addItem(it).values()) {
                p.getWorld().dropItem(p.getLocation(), rest);
            }
        }
    }

    private void unregister() {
        ACTIVE.remove(a.getUniqueId());
        ACTIVE.remove(b.getUniqueId());
    }

    private void complete() {
        if (done) return;
        done = true;
        List<ItemStack> fromA = take(invA);
        List<ItemStack> fromB = take(invB);
        give(b, fromA);
        give(a, fromB);
        unregister();
        Msg.send(a, "&aWymiana zakonczona.");
        Msg.send(b, "&aWymiana zakonczona.");
        Bukkit.getScheduler().runTask(pl, () -> {
            a.closeInventory();
            b.closeInventory();
        });
    }

    /** Anuluje wymiane i oddaje przedmioty wlascicielom. closer - gracz, ktoremu okno juz sie zamyka (moze byc null). */
    public void cancel(String reason, Player closer) {
        if (done) return;
        done = true;
        give(a, take(invA));
        give(b, take(invB));
        unregister();
        Msg.send(a, reason);
        Msg.send(b, reason);
        for (Player p : new Player[]{a, b}) {
            if (p.equals(closer) || !p.isOnline()) continue;
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Holder) p.closeInventory();
        }
    }

    public static void cancelFor(Player p) {
        Trade t = ACTIVE.get(p.getUniqueId());
        if (t != null) t.cancel("&cWymiana anulowana.", p);
    }

    public static void cancelAll() {
        for (Trade t : new HashSet<>(ACTIVE.values())) t.cancel("&cWymiana anulowana (restart).", null);
    }
}
