package fr.blockox.cosmetics;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Les cosmetiques portes sur la tete : un objet (du papier) qui prend un MODELE 3D du pack (Blockoxia_Pack/modeles.py)
 * et qu'on pose dans la case du casque. Le jeu le dessine sur la tete du joueur, pour tout le monde.
 * Pour l'instant : une commande d'essai pour le staff (/cosmetique chapeau|couronne|retirer). L'achat en Gemmes viendra
 * ensuite. Le cosmetique est marque : on ne peut ni le jeter, ni le sortir de sa case. */
public final class CosmeticsModule implements TabExecutor, Listener {
    /** nom du modele dans le pack -> nom affiche */
    private static final Map<String, String> HATS = new LinkedHashMap<>();

    static {
        HATS.put("chapeau", "Haut-de-forme");
        HATS.put("couronne", "Couronne");
    }

    private final JavaPlugin plugin;
    private final NamespacedKey mark;

    public CosmeticsModule(JavaPlugin plugin) {
        this.plugin = plugin;
        this.mark = new NamespacedKey(plugin, "cosmetique");
    }

    public void enable() {
        PluginCommand cmd = plugin.getCommand("cosmetique");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private ItemStack hat(String id) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("blockoxia", id));
        meta.displayName(Component.text(HATS.get(id), TextColor.color(0xFFB320)).decoration(TextDecoration.ITALIC, false)
                .decorate(TextDecoration.BOLD));
        meta.lore(List.of(Component.text("Cosmétique Blockoxia", TextColor.color(0x9A9AA8)).decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(mark, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isCosmetic(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(mark);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Seul un joueur peut porter un cosmétique.");
            return true;
        }
        String id = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        ItemStack current = p.getInventory().getHelmet();
        if (id.equals("retirer")) {
            if (isCosmetic(current)) {
                p.getInventory().setHelmet(null);
                p.sendMessage(Component.text("Cosmétique retiré.", TextColor.color(0x9A9AA8)));
            }
            return true;
        }
        if (!HATS.containsKey(id)) {
            p.sendMessage(Component.text("/" + label + " " + String.join("|", HATS.keySet()) + "|retirer", TextColor.color(0x9A9AA8)));
            return true;
        }
        wear(p, id);
        return true;
    }

    /** Pour le magasin : enleve le cosmetique porte (un cosmetique ne se sort pas a la main). */
    public void remove(Player p) {
        if (isCosmetic(p.getInventory().getHelmet())) {
            p.getInventory().setHelmet(null);
            p.sendMessage(Component.text("Cosmétique retiré.", TextColor.color(0x9A9AA8)));
        }
    }

    /** Pour le magasin (BoutiqueModule) : ce cosmetique existe-t-il ? */
    public boolean exists(String id) {
        return HATS.containsKey(id);
    }

    /** Pour le magasin : l'objet a montrer dans le menu (le vrai modele 3D). */
    public ItemStack preview(String id) {
        return hat(id);
    }

    /** Met le cosmetique sur la tete (refuse si le joueur porte un vrai casque). Rend true si c'est fait. */
    public boolean wear(Player p, String id) {
        ItemStack current = p.getInventory().getHelmet();
        if (current != null && !current.getType().isAir() && !isCosmetic(current)) {
            p.sendMessage(Component.text("Enlève d'abord ton casque.", TextColor.color(0xFF6A6A)));
            return false;
        }
        p.getInventory().setHelmet(hat(id));
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_GOLD, 1f, 1.2f);
        p.sendMessage(Component.text("Tu portes : ", TextColor.color(0xF2F2F6))
                .append(Component.text(HATS.get(id), TextColor.color(0xFFB320))).append(Component.text(" (touche F5 pour te voir)", TextColor.color(0x9A9AA8))));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : HATS.keySet()) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
            if ("retirer".startsWith(args[0].toLowerCase(Locale.ROOT))) {
                out.add("retirer");
            }
        }
        return out;
    }

    /** Un cosmetique ne se jette pas et ne se deplace pas : il reste sur la tete (il s'enleve par /cosmetique retirer). */
    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (isCosmetic(e.getCurrentItem()) || isCosmetic(e.getCursor())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (isCosmetic(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
        }
    }
}
