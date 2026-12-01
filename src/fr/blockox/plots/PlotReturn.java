package fr.blockox.plots;

import fr.blockox.plots.PlotStore.Plot;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Ou l'on arrive en entrant dans le Creatif (Meox : "la ou j'etais") : la ou on l'avait quitte ; la toute premiere
 * fois, sur sa parcelle s'il en a une ; sinon au spawn. Les positions sont gardees dans lastpos.yml. */
final class PlotReturn implements Listener {
    /** Le plugin d'inventaires et l'arrivee du monde passent d'abord ; on deplace le joueur juste apres. */
    private static final long AFTER_ARRIVAL = 3L;
    private final PlotsModule plots;
    private final File file;
    private final Map<UUID, double[]> last = new HashMap<>();

    PlotReturn(PlotsModule plots) {
        this.plots = plots;
        this.file = new File(plots.plugin.getDataFolder(), "lastpos.yml");
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        for (String key : data.getKeys(false)) {
            List<Double> v = data.getDoubleList(key);
            if (v.size() == 5) {
                try {
                    last.put(UUID.fromString(key), new double[] {v.get(0), v.get(1), v.get(2), v.get(3), v.get(4)});
                } catch (IllegalArgumentException ignored) {
                    // une ligne abimee a la main : on l'ignore
                }
            }
        }
    }

    private void remember(Player p, Location at) {
        last.put(p.getUniqueId(), new double[] {at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch()});
        YamlConfiguration data = new YamlConfiguration();
        for (Map.Entry<UUID, double[]> e : last.entrySet()) {
            double[] v = e.getValue();
            data.set(e.getKey().toString(), List.of(v[0], v[1], v[2], v[3], v[4]));
        }
        try {
            data.save(file);
        } catch (IOException ex) {
            plots.plugin.getLogger().warning("lastpos.yml non sauvegarde : " + ex.getMessage());
        }
    }

    /** On quitte le Creatif (vers le hub, la survie...) : on note ou l'on etait. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLeave(PlayerTeleportEvent e) {
        if (plots.isPlotWorld(e.getFrom().getWorld()) && !plots.isPlotWorld(e.getTo().getWorld())) {
            remember(e.getPlayer(), e.getFrom());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (plots.isPlotWorld(e.getPlayer().getWorld())) {
            remember(e.getPlayer(), e.getPlayer().getLocation());
        }
    }

    @EventHandler
    public void onArrive(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (!plots.isPlotWorld(p.getWorld())) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plots.plugin, () -> {
            World world = p.getWorld();
            if (!p.isOnline() || !plots.isPlotWorld(world)) {
                return;
            }
            double[] v = last.get(p.getUniqueId());
            if (v != null) {
                p.teleportAsync(new Location(world, v[0], v[1], v[2], (float) v[3], (float) v[4]));
                return;
            }
            List<Plot> mine = plots.store.ownedBy(p.getUniqueId());
            if (!mine.isEmpty()) {
                plots.teleport(p, mine.get(0));
            }
        }, AFTER_ARRIVAL);
    }
}
