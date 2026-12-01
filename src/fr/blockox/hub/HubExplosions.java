package fr.blockox.hub;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** LE HUB NE PEUT PAS EXPLOSER (Meox, 01/12 : "on pouvait exploser le hub avec les cristaux de l'End et la TNT").
 * Dans les mondes du hub (hub, hub_nether, hub_the_end) :
 * - la TNT ne s'allume pas, et rien ne prepare une explosion (TNT, cristal de l'End, creeper, boule de feu...) ;
 * - si une explosion part quand meme (lit, ancre de reapparition...), elle ne casse aucun bloc ;
 * - les cadres et les tableaux ne tombent pas, et les explosions ne blessent personne.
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
    public void onTnt(TNTPrimeEvent e) {
        if (hub(e.getBlock().getWorld())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrime(ExplosionPrimeEvent e) {
        if (hub(e.getEntity().getWorld())) {
            e.setCancelled(true);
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
