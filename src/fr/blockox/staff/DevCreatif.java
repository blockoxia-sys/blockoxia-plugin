package fr.blockox.staff;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Les devs (Meox, Blood_Mirage : permission blockoxia.dev.creatif, donnee aux ops) passent en CREATIF tout seuls au
 * hub et au Creatif : sinon DeluxeHub les remet en aventure a chaque connexion et Multiverse a chaque changement de
 * monde. En SURVIE ils restent en survie (le vrai jeu se teste comme un joueur ; /gamemode reste possible). */
public final class DevCreatif implements Listener {
    public static final String PERMISSION = "blockoxia.dev.creatif";
    /** DeluxeHub pose l'aventure a la connexion, Multiverse 1 tick apres un changement de monde : on passe apres eux. */
    private static final long AFTER_JOIN = 30L, AFTER_WORLD = 5L;

    private final JavaPlugin plugin;

    public DevCreatif(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private static boolean survie(Player p) {
        return p.getWorld().getName().startsWith("survie");
    }

    private void later(Player p, long ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && p.hasPermission(PERMISSION) && !survie(p)
                    && p.getGameMode() != GameMode.CREATIVE && p.getGameMode() != GameMode.SPECTATOR) {
                p.setGameMode(GameMode.CREATIVE);
            }
        }, ticks);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        later(e.getPlayer(), AFTER_JOIN);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        later(e.getPlayer(), AFTER_WORLD);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        later(e.getPlayer(), AFTER_WORLD);
    }
}
