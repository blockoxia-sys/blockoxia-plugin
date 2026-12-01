package fr.blockox.hub;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/** Le JUMP PAD du hub (Meox, 30/11 : "un big jumping pad qui balance le joueur vers l'avant") : le rond lumineux sur le
 * balcon en demi-cercle, devant le spawn. On marche dessus, on est projete vers l'avant (+z), au-dessus des marches et
 * de la fontaine, et on atterrit au bout de la place, devant le pont de l'arbre (~55 blocs : calcule sur la physique du
 * jeu, freinage de l'air 0.91 par tick). Pas de degats de chute au hub (DeluxeHub). Le decor est pose par le datapack
 * du hub (hubtools/design3.py : PAD_C, PAD_R). */
public final class HubPad implements Listener {
    private static final String WORLD = "hub";
    private static final int CX = 0, CZ = -175;
    private static final double RADIUS = 2.6, FEET = 104.0;
    private static final Vector LAUNCH = new Vector(0.0, 1.5, 5.0);
    private static final long COOLDOWN_MS = 1500;

    private final JavaPlugin plugin;
    private final Map<UUID, Long> last = new HashMap<>();

    public HubPad(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // le pad "respire" : des etincelles qui montent, pour qu'on le reconnaisse de loin
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            World w = Bukkit.getWorld(WORLD);
            if (w == null || w.getPlayers().isEmpty()) {
                return;
            }
            Location c = new Location(w, CX + 0.5, FEET + 0.1, CZ + 0.5);
            w.spawnParticle(Particle.END_ROD, c, 6, 1.4, 0.1, 1.4, 0.03);
            w.spawnParticle(Particle.CLOUD, c, 3, 1.6, 0.05, 1.6, 0.01);
        }, 40L, 8L);
    }

    private static boolean onPad(Location to) {
        if (to.getWorld() == null || !WORLD.equals(to.getWorld().getName())) {
            return false;
        }
        double y = to.getY();
        if (y < FEET - 0.01 || y > FEET + 0.6) {
            return false;
        }
        return Math.hypot(to.getBlockX() - CX, to.getBlockZ() - CZ) <= RADIUS;
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location to = e.getTo();
        Player p = e.getPlayer();
        if (p.isFlying() || !onPad(to)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long before = last.get(p.getUniqueId());
        if (before != null && now - before < COOLDOWN_MS) {
            return;
        }
        last.put(p.getUniqueId(), now);
        p.setVelocity(LAUNCH);
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_WIND_CHARGE_WIND_BURST, 1.0f, 0.9f);
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.2f);
        w.spawnParticle(Particle.CLOUD, p.getLocation(), 30, 0.6, 0.2, 0.6, 0.08);
        // une trainee pendant le vol
        int[] ticks = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (!p.isOnline() || ticks[0]++ > 40 || (ticks[0] > 5 && p.isOnGround())) {
                task.cancel();
                return;
            }
            w.spawnParticle(Particle.FIREWORK, p.getLocation().add(0, 0.6, 0), 2, 0.15, 0.15, 0.15, 0.01);
            w.spawnParticle(Particle.CLOUD, p.getLocation(), 1, 0.1, 0.1, 0.1, 0.0);
        }, 1L, 1L);
    }
}
