package fr.blockox.staff;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** /rubis : le set complet en EMERAUDE ROUGE, pour le voir en jeu (Meox, 01/12 : "mets les equipements dans le
 * serveur"). Les dessins sont dans le pack (blockoxia:rubis_<objet>, l'armure portee : equipement blockoxia:rubis).
 * Ce sont des objets en diamant habilles : leurs vraies stats et la facon de les gagner, c'est la Prison (Matheo).
 * Les devs seulement (permission blockoxia.dev.deco). */
public final class RubisKit implements CommandExecutor {
    private static final String[][] ITEMS = {   // objet de base, modele, nom, emplacement porte (null : en main)
        {"diamond_sword", "epee", "Épée en émeraude rouge", null},
        {"diamond_pickaxe", "pioche", "Pioche en émeraude rouge", null},
        {"diamond_axe", "hache", "Hache en émeraude rouge", null},
        {"diamond_shovel", "pelle", "Pelle en émeraude rouge", null},
        {"diamond_hoe", "houe", "Houe en émeraude rouge", null},
        {"mace", "marteau", "Marteau en émeraude rouge", null},
        {"diamond_helmet", "casque", "Casque en émeraude rouge", "head"},
        {"diamond_chestplate", "plastron", "Plastron en émeraude rouge", "chest"},
        {"diamond_leggings", "jambieres", "Jambières en émeraude rouge", "legs"},
        {"diamond_boots", "bottes", "Bottes en émeraude rouge", "feet"},
    };

    private final JavaPlugin plugin;
    private MarteauJesus jesus;

    public RubisKit(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        if (plugin.getCommand("rubis") != null) {
            plugin.getCommand("rubis").setExecutor(this);
        }
        jesus = new MarteauJesus(plugin);   // /rubis jesus : le marteau des devs (03/12)
        jesus.enable();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Seul un joueur peut recevoir le set.");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("jesus")) {
            jesus.give(p);
            return true;
        }
        for (String[] it : ITEMS) {
            StringBuilder c = new StringBuilder("give ").append(p.getName()).append(" minecraft:").append(it[0])
                    .append("[minecraft:item_model=\"blockoxia:rubis_").append(it[1]).append("\"")
                    .append(",minecraft:item_name=\"").append(it[2]).append("\"");
            if (it[3] != null) {
                c.append(",minecraft:equippable={slot:\"").append(it[3]).append("\",asset_id:\"blockoxia:rubis\"}");
            }
            c.append("]");
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.toString());
        }
        p.sendMessage(net.kyori.adventure.text.Component.text("Voilà le set en émeraude rouge !",
                net.kyori.adventure.text.format.NamedTextColor.RED));
        return true;
    }
}
