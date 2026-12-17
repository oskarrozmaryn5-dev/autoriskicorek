package pl.anarchia.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

/** Bany i muty zapisywane w punishments.yml. until = 0 oznacza kare permanentna. */
public final class Punish {
    private final File file;
    private final YamlConfiguration y;

    Punish(Core pl) {
        this.file = new File(pl.getDataFolder(), "punishments.yml");
        this.y = YamlConfiguration.loadConfiguration(file);
    }

    private synchronized void save() {
        try {
            y.save(file);
        } catch (IOException e) {
            Core.get().getLogger().warning("Nie udalo sie zapisac punishments.yml: " + e.getMessage());
        }
    }

    public synchronized void add(String type, UUID id, String name, String reason, String by, long until) {
        String p = type + "." + id;
        y.set(p + ".name", name);
        y.set(p + ".reason", reason);
        y.set(p + ".by", by);
        y.set(p + ".until", until);
        y.set(p + ".at", System.currentTimeMillis());
        save();
    }

    public synchronized boolean remove(String type, UUID id) {
        if (!y.contains(type + "." + id)) return false;
        y.set(type + "." + id, null);
        save();
        return true;
    }

    /** @return aktywna kara albo null (wygasle sa usuwane) */
    public synchronized ConfigurationSection get(String type, UUID id) {
        ConfigurationSection s = y.getConfigurationSection(type + "." + id);
        if (s == null) return null;
        long until = s.getLong("until", 0);
        if (until > 0 && System.currentTimeMillis() > until) {
            y.set(type + "." + id, null);
            save();
            return null;
        }
        return s;
    }

    public ConfigurationSection ban(UUID id) {
        return get("bans", id);
    }

    public ConfigurationSection mute(UUID id) {
        return get("mutes", id);
    }
}
