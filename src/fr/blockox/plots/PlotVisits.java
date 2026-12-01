package fr.blockox.plots;

import fr.blockox.plots.PlotStore.Plot;
import java.time.Duration;
import java.util.Objects;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Ce qui se passe quand on se promene dans le monde des parcelles. */
final class PlotVisits implements Listener {
    private final PlotsModule plots;
    private final PlotMenus menus;

    PlotVisits(PlotsModule plots, PlotMenus menus) {
        this.plots = plots;
        this.menus = menus;
    }

    /** En entrant sur une parcelle : son nom, son heure, sa meteo. Fermee : on ne passe pas. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom(), to = e.getTo();
        if (!plots.isPlotWorld(to.getWorld())) {
            return;
        }
        if (to.getY() < to.getWorld().getMinHeight() - 3) {
            // le filet : quelqu'un passe quand meme sous la bedrock, on le remet sur le chemin
            e.getPlayer().setFallDistance(0);
            e.getPlayer().teleportAsync(to.getWorld().getSpawnLocation());
            return;
        }
        if (from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        PlotId fromId = Grid.idAt(from), toId = Grid.idAt(to);
        if (Objects.equals(fromId, toId)) {
            return;
        }
        Player p = e.getPlayer();
        Plot plot = plots.store.get(toId);
        if (plot != null && !plots.canEnter(p, plot)) {
            e.setCancelled(true);
            p.sendActionBar(Txt.c("La parcelle de " + plot.ownerName + " est fermée aux visiteurs.", Txt.RED));
            return;
        }
        enter(p, toId, plot);
    }

    private void enter(Player p, PlotId id, Plot plot) {
        plots.applyView(p, plot);
        if (plot != null) {
            p.sendActionBar(Txt.c("Parcelle de ", Txt.TEXT).append(Txt.b(plot.ownerName, Txt.GOLD)));
        } else if (id != null) {
            p.sendActionBar(Txt.c("Parcelle libre · ", Txt.TEXT).append(Txt.c("/plot prendre", Txt.GREEN)));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Location to = e.getTo();
        if (!plots.isPlotWorld(to.getWorld())) {
            return;
        }
        Plot plot = plots.plotAt(to);
        Player p = e.getPlayer();
        if (plot != null && !plots.canEnter(p, plot)) {
            e.setCancelled(true);
            Txt.bad(p, "La parcelle de " + plot.ownerName + " est fermée aux visiteurs.");
            return;
        }
        Bukkit.getScheduler().runTask(plots.plugin, () -> enter(p, Grid.idAt(to), plot));
    }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (plots.isPlotWorld(p.getWorld())) {
            welcome(p);
        } else if (plots.isPlotWorld(e.getFrom())) {
            p.resetPlayerTime();
            p.resetPlayerWeather();
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (plots.isPlotWorld(e.getPlayer().getWorld())) {
            welcome(e.getPlayer());
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plots.plugin, () -> {
            if (p.isOnline() && plots.isPlotWorld(p.getWorld())) {
                plots.giveMenuItem(p);
            }
        }, 5L);
    }

    /** L'arrivee dans le Creatif : un titre, et l'etoile du menu dans la barre. Un peu apres l'arrivee : le plugin
     * d'inventaires remplace l'inventaire en changeant de monde, une etoile donnee tout de suite serait effacee. */
    private void welcome(Player p) {
        p.showTitle(Title.title(Txt.b("CRÉATIF", Txt.GOLD), Txt.c("Clic droit sur l'étoile : tes parcelles", Txt.TEXT),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2500), Duration.ofMillis(700))));
        Bukkit.getScheduler().runTaskLater(plots.plugin, () -> {
            if (p.isOnline() && plots.isPlotWorld(p.getWorld())) {
                plots.giveMenuItem(p);
                plots.applyView(p, plots.plotAt(p.getLocation()));
            }
        }, 10L);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMenuItem(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL || !plots.isMenuItem(e.getItem())) {
            return;
        }
        e.setCancelled(true);
        if (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            if (plots.isPlotWorld(e.getPlayer().getWorld())) {
                menus.openMain(e.getPlayer());
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (plots.isMenuItem(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
        }
    }

    /** Pas de creatures sur les chemins, pas d'apparitions naturelles, et au plus CREATURE_CAP par parcelle. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(EntitySpawnEvent e) {
        Entity entity = e.getEntity();
        World world = entity.getWorld();
        if (!plots.isPlotWorld(world) || !PlotsModule.counts(entity)) {
            return;
        }
        if (e instanceof CreatureSpawnEvent cse && (cse.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL
                || cse.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CHUNK_GEN)) {
            e.setCancelled(true);
            return;
        }
        PlotId id = Grid.idAt(entity.getLocation());
        Plot plot = plots.store.get(id);
        if (plot == null) {
            e.setCancelled(true);
            return;
        }
        if (plots.creatures(world, id) >= PlotsModule.CREATURE_CAP) {
            e.setCancelled(true);
            for (Player p : plots.playersOn(plot)) {
                p.sendActionBar(Txt.c("Trop de créatures sur cette parcelle (" + PlotsModule.CREATURE_CAP + " au plus).", Txt.RED));
            }
        }
    }
}
