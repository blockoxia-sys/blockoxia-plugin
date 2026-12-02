package fr.blockox.prison;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** LA BARRE DE LA PRISON (Meox, 02/12 : "le joueur doit parcourir des kilometres avant la mine A ; un objet en case 5
 * qui ouvre un menu pour aller directement dans les zones qu'il a debloquees, et la boussole en case 1 ; simple,
 * pratique, efficace").
 * Dans le monde de la Prison, deux objets fixes : la BOUSSOLE des modes en case 1 (/modes : revenir au hub, changer de
 * mode) et la CARTE DES MINES en case 5 (/mines : le menu de Matheo, un clic sur une mine debloquee y teleporte).
 * On ne peut ni les jeter, ni les deplacer, ni les perdre a la mort (rendus a la reapparition). Les objets du hub
 * (DeluxeHub : livre, boussole, colorant, nom en "(clic droit)") sont retires de l'inventaire de la Prison. */
public final class PrisonBarre implements Listener {
    private static final int CASE_MODES = 0, CASE_MINES = 4;
    private static final List<Material> HUB = List.of(Material.COMPASS, Material.BOOK, Material.LIME_DYE, Material.GRAY_DYE);
    private final JavaPlugin plugin;
    private final String monde;
    private final NamespacedKey key;

    public PrisonBarre(JavaPlugin plugin, String monde) {
        this.plugin = plugin;
        this.monde = monde;
        this.key = new NamespacedKey(plugin, "prison_barre");
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player p : Bukkit.getOnlinePlayers()) {
            ranger(p);
        }
    }

    private boolean ici(Player p) {
        return p.isOnline() && p.getWorld().getName().equals(monde);
    }

    private ItemStack objet(String id) {
        boolean modes = id.equals("modes");
        ItemStack it = new ItemStack(modes ? Material.COMPASS : Material.MAP);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(modes ? "Les modes" : "Les mines", modes ? NamedTextColor.GOLD : NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false).decorate(TextDecoration.BOLD));
        meta.lore(List.of(Component.text(modes ? "Clic droit : changer de mode (retour au hub : /hub)" : "Clic droit : aller dans une mine débloquée",
                NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    private String idDe(ItemStack it) {
        if (it == null || !it.hasItemMeta()) {
            return null;
        }
        return it.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    private static boolean objetDuHub(ItemStack it) {
        if (it == null || !HUB.contains(it.getType()) || !it.hasItemMeta() || !it.getItemMeta().hasDisplayName()) {
            return false;
        }
        return PlainTextComponentSerializer.plainText().serialize(it.getItemMeta().displayName()).endsWith("(clic droit)");
    }

    /** Les deux objets a leur place, en un seul exemplaire ; ce qui occupait leur case est range ailleurs. */
    private void ranger(Player p) {
        if (!ici(p)) {
            return;
        }
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (objetDuHub(it) || (idDe(it) != null && i != CASE_MODES && i != CASE_MINES)) {
                inv.setItem(i, null);
            }
        }
        poser(p, CASE_MODES, "modes");
        poser(p, CASE_MINES, "mines");
    }

    private void poser(Player p, int slot, String id) {
        PlayerInventory inv = p.getInventory();
        ItemStack there = inv.getItem(slot);
        if (id.equals(idDe(there))) {
            return;
        }
        inv.setItem(slot, objet(id));
        if (there != null && !there.getType().isAir()) {                  // ce qui etait la va ailleurs (ou par terre)
            inv.addItem(there).values().forEach(rest -> p.getWorld().dropItemNaturally(p.getLocation(), rest));
        }
    }

    private void plusTard(Player p, long ticks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> ranger(p), ticks);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plusTard(e.getPlayer(), 15);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        plusTard(e.getPlayer(), 10);                 // (apres Multiverse-Inventories, qui change l'inventaire)
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        plusTard(e.getPlayer(), 5);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(it -> idDe(it) != null);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) {
            return;
        }
        String id = idDe(e.getItem());
        if (id == null) {
            return;
        }
        e.setCancelled(true);
        e.getPlayer().performCommand(id.equals("modes") ? "modes" : "mines");
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (idDe(e.getItemDrop().getItemStack()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (idDe(e.getMainHandItem()) != null || idDe(e.getOffHandItem()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !ici(p)) {
            return;
        }
        ItemStack hotbar = e.getHotbarButton() >= 0 ? p.getInventory().getItem(e.getHotbarButton()) : null;
        if (idDe(e.getCurrentItem()) != null || idDe(e.getCursor()) != null || idDe(hotbar) != null) {
            e.setCancelled(true);
        }
    }
}
