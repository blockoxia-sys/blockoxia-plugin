package fr.blockox.hub;

import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Les regles de jeu communes a TOUS les mondes (hub, Survie, Creatif, Prison...).
 * - La BARRE DE LOCALISATION de la 26.x (les points qui montrent ou sont les autres joueurs, dessines sur la barre
 *   d'XP) : coupee (Meox, 02/12 : elle se superposait a notre barre de niveau "LV"). Posee a chaque chargement de
 *   monde (le plugin demarre avant les mondes, et Multiverse en charge d'autres ensuite). */
public final class ReglesMondes implements Listener {
    private final JavaPlugin plugin;

    public ReglesMondes(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (World w : Bukkit.getWorlds()) {
            apply(w);
        }
    }

    @EventHandler
    public void onLoad(WorldLoadEvent e) {
        apply(e.getWorld());
    }

    private void apply(World w) {
        if (!Boolean.FALSE.equals(w.getGameRuleValue(GameRule.LOCATOR_BAR))) {
            w.setGameRule(GameRule.LOCATOR_BAR, false);
            plugin.getLogger().info("Barre de localisation coupee : " + w.getName());
        }
    }
}
