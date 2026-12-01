package fr.blockox.hub;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** LE HUB NE PEUT PAS ETRE DETRUIT (Meox, 01/12 : "il faut que ca explose, ok, mais faut pas que ca DETRUISE").
 * Dans les mondes du hub (hub, hub_nether, hub_the_end), la TNT, les cristaux de l'End, les creepers, les lits...
 * EXPLOSENT normalement (le bruit, la fumee, le recul : c'est fun), mais :
 * - aucun bloc n'est casse, et rien ne prend feu ;
 * - les cadres et les tableaux ne tombent pas, et les explosions ne font perdre de vie a personne.
 * Les autres mondes ne changent pas (en Survie, les explosions font partie du jeu ; le Creatif a ses protections). */
public final class HubExplosions implements Listener {
    private final JavaPlugin plugin;

    public HubExplosions(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private static boolean hub(World w) {
        return w != null && w.getName().startsWith("hub");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrime(ExplosionPrimeEvent e) {
        if (hub(e.getEntity().getWorld())) {
            e.setFire(false);                         // l'explosion a lieu (c'est fun), mais sans mettre le feu
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (hub(e.getEntity().getWorld())) {
            e.blockList().clear();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (hub(e.getBlock().getWorld())) {
            e.blockList().clear();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHanging(HangingBreakEvent e) {
        if (e.getCause() == HangingBreakEvent.RemoveCause.EXPLOSION && hub(e.getEntity().getWorld())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlast(EntityDamageEvent e) {
        EntityDamageEvent.DamageCause c = e.getCause();
        if ((c == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION || c == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION)
                && hub(e.getEntity().getWorld())) {
            e.setCancelled(true);                     // ni les joueurs, ni les PNJ, ni les supports d'armure
        }
    }
}
