package pl.anarchia.core;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Zgloszenia graczy (/report) zapisywane w reports.yml jako "data|zglaszajacy|cel|powod". */
public final class Reports {
    private final File file;
    private final YamlConfiguration y;

    Reports(Core pl) {
        this.file = new File(pl.getDataFolder(), "reports.yml");
        this.y = YamlConfiguration.loadConfiguration(file);
    }

    private void save() {
        try {
            y.save(file);
        } catch (IOException e) {
            Core.get().getLogger().warning("Nie udalo sie zapisac reports.yml: " + e.getMessage());
        }
    }

    public synchronized void add(String by, String target, String reason) {
        List<String> l = new ArrayList<>(y.getStringList("reports"));
        l.add(new SimpleDateFormat("dd.MM HH:mm").format(new Date()) + "|" + by + "|" + target + "|" + reason.replace("|", "/"));
        y.set("reports", l);
        save();
    }

    public synchronized List<String> last(int n) {
        List<String> l = y.getStringList("reports");
        return new ArrayList<>(l.subList(Math.max(0, l.size() - n), l.size()));
    }

    public synchronized void clear() {
        y.set("reports", new ArrayList<String>());
        save();
    }
}
