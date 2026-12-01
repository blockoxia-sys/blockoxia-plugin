package fr.blockox.plots;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** Qui possede quelle parcelle, qui peut y construire, et ses reglages. Tout est garde dans plugins/Blockoxia/plots.yml. */
final class PlotStore {
    /** Les heures qu'un proprietaire peut choisir pour sa parcelle (heure du jeu en ticks). */
    static final String[] TIME_NAMES = {"Jour", "Coucher de soleil", "Nuit", "Lever du soleil"};
    static final long[] TIME_TICKS = {6000L, 12500L, 18000L, 23200L};

    static final class Plot {
        final PlotId id;
        final UUID owner;
        String ownerName;
        long created;
        int time;
        boolean rain;
        boolean closed;
        final Map<UUID, String> helpers = new LinkedHashMap<>();

        Plot(PlotId id, UUID owner, String ownerName, long created) {
            this.id = id;
            this.owner = owner;
            this.ownerName = ownerName;
            this.created = created;
        }

        boolean canBuild(UUID player) {
            return owner.equals(player) || helpers.containsKey(player);
        }
    }

    private final File file;
    private final Logger log;
    private final Map<PlotId, Plot> plots = new LinkedHashMap<>();

    PlotStore(File folder, Logger log) {
        folder.mkdirs();
        this.file = new File(folder, "plots.yml");
        this.log = log;
    }

    void load() {
        plots.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("plots");
        if (root == null) {
            return;
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) {
                continue;
            }
            try {
                PlotId id = PlotId.parse(key);
                Plot plot = new Plot(id, UUID.fromString(s.getString("owner", "")), s.getString("name", "?"),
                        s.getLong("created", System.currentTimeMillis()));
                plot.time = Math.floorMod(s.getInt("time", 0), TIME_TICKS.length);
                plot.rain = s.getBoolean("rain", false);
                plot.closed = s.getBoolean("closed", false);
                ConfigurationSection helpers = s.getConfigurationSection("helpers");
                if (helpers != null) {
                    for (String uuid : helpers.getKeys(false)) {
                        plot.helpers.put(UUID.fromString(uuid), helpers.getString(uuid, "?"));
                    }
                }
                plots.put(id, plot);
            } catch (IllegalArgumentException e) {
                log.warning("[Blockoxia] parcelle illisible ignoree : " + key);
            }
        }
    }

    void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Plot plot : plots.values()) {
            String base = "plots." + plot.id;
            yaml.set(base + ".owner", plot.owner.toString());
            yaml.set(base + ".name", plot.ownerName);
            yaml.set(base + ".created", plot.created);
            yaml.set(base + ".time", plot.time);
            yaml.set(base + ".rain", plot.rain);
            yaml.set(base + ".closed", plot.closed);
            for (Map.Entry<UUID, String> helper : plot.helpers.entrySet()) {
                yaml.set(base + ".helpers." + helper.getKey(), helper.getValue());
            }
        }
        try {
            yaml.save(file);
        } catch (IOException e) {
            log.severe("[Blockoxia] impossible d'enregistrer les parcelles : " + e.getMessage());
        }
    }

    Plot get(PlotId id) {
        return id == null ? null : plots.get(id);
    }

    Collection<Plot> all() {
        return plots.values();
    }

    List<Plot> ownedBy(UUID player) {
        List<Plot> list = new ArrayList<>();
        for (Plot plot : plots.values()) {
            if (plot.owner.equals(player)) {
                list.add(plot);
            }
        }
        return list;
    }

    List<Plot> ownedBy(String name) {
        List<Plot> list = new ArrayList<>();
        for (Plot plot : plots.values()) {
            if (plot.ownerName.equalsIgnoreCase(name)) {
                list.add(plot);
            }
        }
        return list;
    }

    List<String> ownerNames() {
        List<String> names = new ArrayList<>();
        for (Plot plot : plots.values()) {
            if (!names.contains(plot.ownerName)) {
                names.add(plot.ownerName);
            }
        }
        return names;
    }

    Plot claim(PlotId id, UUID owner, String name) {
        Plot plot = new Plot(id, owner, name, System.currentTimeMillis());
        plots.put(id, plot);
        save();
        return plot;
    }

    void remove(PlotId id) {
        plots.remove(id);
        save();
    }

    /** La premiere parcelle libre, en tournant en spirale autour du centre du monde (sans celles qu'on vide encore). */
    PlotId nextFree(Set<PlotId> skip) {
        for (int ring = 0; ring < 1000; ring++) {
            for (int x = -ring; x <= ring; x++) {
                for (int z = -ring; z <= ring; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != ring) {
                        continue;
                    }
                    PlotId id = new PlotId(x, z);
                    if (!plots.containsKey(id) && !skip.contains(id)) {
                        return id;
                    }
                }
            }
        }
        throw new IllegalStateException("plus de parcelle libre");
    }
}
