package pl.anarchia.core;

import java.io.File;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DataStore {
    private final File dir;
    private final Map<UUID, PlayerData> cache = new ConcurrentHashMap<>();

    DataStore(File base) {
        this.dir = new File(base, "players");
        this.dir.mkdirs();
    }

    public PlayerData get(UUID id) {
        return cache.computeIfAbsent(id, i -> new PlayerData(new File(dir, i + ".yml")));
    }

    public void unload(UUID id) {
        PlayerData d = cache.remove(id);
        if (d != null) d.save();
    }

    public void saveAll() {
        cache.values().forEach(PlayerData::save);
    }
}
