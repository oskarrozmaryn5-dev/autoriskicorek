package pl.anarchia.core;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class PlayerData {
    private final File file;
    private final YamlConfiguration y;

    PlayerData(File file) {
        this.file = file;
        this.y = YamlConfiguration.loadConfiguration(file);
    }

    public YamlConfiguration y() {
        return y;
    }

    public synchronized void save() {
        try {
            y.save(file);
        } catch (IOException e) {
            Core.get().getLogger().warning("Nie udalo sie zapisac " + file.getName() + ": " + e.getMessage());
        }
    }

    public Set<String> homeNames() {
        ConfigurationSection s = y.getConfigurationSection("homes");
        return s == null ? new TreeSet<>() : new TreeSet<>(s.getKeys(false));
    }

    public Location home(String name) {
        return y.getLocation("homes." + name);
    }

    public void setHome(String name, Location l) {
        y.set("homes." + name, l);
    }

    public void delHome(String name) {
        y.set("homes." + name, null);
    }

    public boolean flag(String key) {
        return y.getBoolean("settings." + key, true);
    }

    public void setFlag(String key, boolean v) {
        y.set("settings." + key, v);
    }

    public boolean ignores(UUID u) {
        return y.getStringList("ignore").contains(u.toString());
    }

    /** @return true jesli dodano do ignorowanych, false jesli usunieto */
    public boolean toggleIgnore(UUID u) {
        List<String> l = new ArrayList<>(y.getStringList("ignore"));
        boolean added = !l.remove(u.toString());
        if (added) l.add(u.toString());
        y.set("ignore", l);
        return added;
    }

    public int hearts() {
        return y.getInt("hearts", 0);
    }

    public void setHearts(int h) {
        y.set("hearts", h);
    }

    public String rank() {
        return y.getString("rank", "gracz");
    }

    public void setRank(String r) {
        y.set("rank", r);
    }

    public long kitUsed(String kit) {
        return y.getLong("kits." + kit, 0L);
    }

    public void setKitUsed(String kit, long when) {
        y.set("kits." + kit, when);
    }
}
