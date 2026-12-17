package pl.anarchia.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;

public final class Msg {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private Msg() {}

    public static Component c(String s) {
        return LEGACY.deserialize(s);
    }

    public static void send(CommandSender to, String s) {
        to.sendMessage(c(Core.get().getConfig().getString("prefix", "") + s));
    }

    public static void raw(CommandSender to, String s) {
        to.sendMessage(c(s));
    }

    public static ItemStack item(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta im = it.getItemMeta();
        im.displayName(c(name).decoration(TextDecoration.ITALIC, false));
        im.lore(Arrays.stream(lore).map(l -> c(l).decoration(TextDecoration.ITALIC, false)).toList());
        it.setItemMeta(im);
        return it;
    }

    /** "30m", "2h", "7d", "10s" -> milisekundy; -1 gdy zly format. */
    public static long parseDuration(String s) {
        if (s == null || s.length() < 2) return -1;
        char unit = Character.toLowerCase(s.charAt(s.length() - 1));
        long n;
        try {
            n = Long.parseLong(s.substring(0, s.length() - 1));
        } catch (NumberFormatException e) {
            return -1;
        }
        if (n <= 0) return -1;
        return switch (unit) {
            case 's' -> n * 1000L;
            case 'm' -> n * 60_000L;
            case 'h' -> n * 3_600_000L;
            case 'd' -> n * 86_400_000L;
            default -> -1;
        };
    }

    public static String time(long sec) {
        long h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) sb.append(h).append("h ");
        if (m > 0) sb.append(m).append("m ");
        if (s > 0 || sb.length() == 0) sb.append(s).append("s");
        return sb.toString().trim();
    }
}
