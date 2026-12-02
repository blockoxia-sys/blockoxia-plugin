package fr.blockox.hub;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** LA LIMITE DU HUB (Meox, 02/12 au soir : "on retire les ponts ; les iles, on les voit depuis le spawn, mais on n'y a
 * plus acces : des iles flottantes, gigantesques, mais que du decor"). Dans le monde du hub, un joueur qui sort de l'ile
 * du spawn (en volant, en sautant, en tombant, ou en descendant l'escalier de l'avenue) revient au point d'apparition.
 * Les devs (blockoxia.dev.deco) et les joueurs en creatif ou spectateur passent : ils construisent le decor. */
public final class HubLimite implements Listener {
    private static final String WORLD = "hub";
    // l'ile du spawn : le temple au nord, la place, jusqu'en haut de l'escalier de l'avenue (z -106)
    private static final double X_MIN = -72, X_MAX = 72, Z_MIN = -236, Z_MAX = -106, Y_MIN = 70;
    private final JavaPlugin plugin;
    private final Map<UUID, Long> lastMessage = new HashMap<>();

    public HubLimite(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private static boolean dehors(Location l) {
        return l.getX() < X_MIN || l.getX() > X_MAX || l.getZ() < Z_MIN || l.getZ() > Z_MAX || l.getY() < Y_MIN;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onMove(PlayerMoveEvent e) {
        Location to = e.getTo();
        if (e.getFrom().getBlockX() == to.getBlockX() && e.getFrom().getBlockY() == to.getBlockY()
                && e.getFrom().getBlockZ() == to.getBlockZ()) {
            return;
        }
        Player p = e.getPlayer();
        if (!p.getWorld().getName().equals(WORLD) || !dehors(to) || p.hasPermission("blockoxia.dev.deco")
                || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || !p.getWorld().getName().equals(WORLD)) {
                return;
            }
            p.setFallDistance(0);
            p.teleport(p.getWorld().getSpawnLocation().add(0.5, 0, 0.5));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.4f);
            long now = System.currentTimeMillis();
            Long before = lastMessage.get(p.getUniqueId());
            if (before == null || now - before > 4000) {
                lastMessage.put(p.getUniqueId(), now);
                p.sendMessage(Component.text("Les îles du ciel, on les admire d'ici ! ", NamedTextColor.GOLD)
                        .append(Component.text("Choisis un mode auprès des personnages.", NamedTextColor.GRAY)));
            }
        });
    }
}
