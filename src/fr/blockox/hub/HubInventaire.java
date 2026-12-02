package fr.blockox.hub;

import java.util.Map;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;

/** L'INVENTAIRE DU HUB TOUJOURS PROPRE (Meox, 02/12, capture de Matheo : des livres x8, deux boussoles, deux colorants).
 * Les objets du hub (la boussole des modes, le livre des infos, le colorant qui cache les joueurs : donnes par
 * DeluxeHub) se dupliquaient : en creatif (les devs, au hub), le jeu laisse cloner n'importe quel objet, et rien ne
 * rangeait ensuite. Ici : apres chaque arrivee au hub et chaque manipulation de l'inventaire au hub, chaque objet du
 * hub reste en UN seul exemplaire, a SA place ; les copies en trop disparaissent. On reconnait un objet du hub a sa
 * matiere ET a son nom qui finit par "(clic droit)" (config de DeluxeHub) : on ne touche a rien d'autre. */
public final class HubInventaire implements Listener {
    private static final String WORLD = "hub";
    // la place de chaque objet du hub (DeluxeHub : custom_join_items et player_hider)
    private static final Map<Material, Integer> HOME = Map.of(Material.COMPASS, 4, Material.BOOK, 0,
            Material.LIME_DYE, 8, Material.GRAY_DYE, 8);
    private final JavaPlugin plugin;

    public HubInventaire(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private static boolean isHubItem(ItemStack it) {
        if (it == null || !HOME.containsKey(it.getType()) || !it.hasItemMeta() || !it.getItemMeta().hasDisplayName()) {
            return false;
        }
        String name = PlainTextComponentSerializer.plainText().serialize(it.getItemMeta().displayName());
        return name.endsWith("(clic droit)");
    }

    /** Un seul exemplaire de chaque objet du hub, a sa place ; les copies ailleurs sont retirees. */
    private void tidy(Player p) {
        if (!p.isOnline() || !p.getWorld().getName().equals(WORLD)) {
            return;
        }
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (!isHubItem(it)) {
                continue;
            }
            if (HOME.get(it.getType()) != i) {
                inv.setItem(i, null);
            } else if (it.getAmount() != 1) {
                it.setAmount(1);
                inv.setItem(i, it);
            }
        }
        ItemStack cursor = p.getItemOnCursor();
        if (isHubItem(cursor)) {
            p.setItemOnCursor(null);
        }
    }

    private void later(HumanEntity h, long ticks) {
        if (h instanceof Player p) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> tidy(p), ticks);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        later(e.getPlayer(), 10L);             // apres DeluxeHub, qui donne ses objets a l'arrivee
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        later(e.getPlayer(), 10L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreative(InventoryCreativeEvent e) {
        later(e.getWhoClicked(), 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent e) {
        later(e.getWhoClicked(), 1L);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        later(e.getPlayer(), 1L);
    }
}
