package fr.blockox.staff;

import fr.blockox.hub.PnjTenue;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/** LA VITRINE DES SACS (Meox, 02/12 : "les sacs sont bien, mets-les sur des PNJ pour voir ce que ca donne en jeu").
 * /vitrine sacs : 10 PNJ en ligne devant le dev, de DOS (on voit leur sac), chacun porte un sac de la Prison
 * (blockoxia:sac_prison_1..10, Blockoxia_Pack/modeles_deco/sacs_prison.py) avec son nom au-dessus.
 * /vitrine retirer : les enleve. Rien n'est sauvegarde : un redemarrage les efface aussi. Pour les devs seulement. */
public final class VitrineSacs implements CommandExecutor {
    public static final String PERMISSION = "blockoxia.dev.deco";
    private static final String[] NOMS = {"Sac de toile", "Sac de cuir", "Sac de mineur", "Sac à charbon", "Sac de fer",
            "Sac de cuivre", "Sac d'or", "Sac de redstone", "Sac d'émeraude", "Sac légendaire"};
    private static final NamedTextColor[] COULEURS = {NamedTextColor.GRAY, NamedTextColor.GOLD, NamedTextColor.GOLD,
            NamedTextColor.DARK_GRAY, NamedTextColor.WHITE, NamedTextColor.GOLD, NamedTextColor.YELLOW, NamedTextColor.RED,
            NamedTextColor.GREEN, NamedTextColor.LIGHT_PURPLE};
    private final JavaPlugin plugin;
    private final NamespacedKey tag;

    public VitrineSacs(JavaPlugin plugin) {
        this.plugin = plugin;
        this.tag = new NamespacedKey(plugin, "vitrine_sacs");
    }

    public void enable() {
        if (plugin.getCommand("vitrine") != null) {
            plugin.getCommand("vitrine").setExecutor(this);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(Component.text("Réservé aux devs.", NamedTextColor.RED));
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("retirer")) {
            sender.sendMessage(Component.text("Vitrine retirée : " + clear() + " entités.", NamedTextColor.GOLD));
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("/vitrine sacs : seulement en jeu (la vitrine se pose devant toi). /vitrine retirer marche partout.");
            return true;
        }
        clear();
        // en ligne devant le joueur (a 4 blocs), de gauche a droite, tous tournes comme lui : on voit leur dos
        float yaw = Math.round(p.getLocation().getYaw() / 90f) * 90f;
        double rad = Math.toRadians(yaw);
        Vector fwd = new Vector(-Math.sin(rad), 0, Math.cos(rad));
        Vector right = new Vector(-fwd.getZ(), 0, fwd.getX());
        Location base = p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5).add(fwd.clone().multiply(4));
        for (int i = 0; i < NOMS.length; i++) {
            Location at = base.clone().add(right.clone().multiply((i - 4.5) * 2.2));
            at.setYaw(yaw);
            at.setPitch(0);
            int n = i + 1;
            Mannequin m = p.getWorld().spawn(at, Mannequin.class, e -> {
                e.setPersistent(false);
                e.setGravity(false);
                e.setInvulnerable(true);
                e.setSilent(true);
                e.setImmovable(true);
                e.setProfile(PnjTenue.profile(UUID.nameUUIDFromBytes(("vitrine" + n).getBytes()), "mineur"));
                e.customName(Component.text(n + ". " + NOMS[n - 1], COULEURS[n - 1]).decorate(TextDecoration.BOLD));
                e.setCustomNameVisible(true);
                e.getPersistentDataContainer().set(tag, PersistentDataType.STRING, "pnj");
            });
            m.setBodyYaw(yaw);
            PnjTenue.backpack(m, tag, "sac", "sac_prison_" + n);
        }
        p.sendMessage(Component.text("Vitrine des 10 sacs posée devant toi (de dos). /vitrine retirer pour l'enlever.",
                NamedTextColor.GOLD));
        return true;
    }

    private int clear() {
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getPersistentDataContainer().has(tag, PersistentDataType.STRING)) {
                    e.remove();
                    n++;
                }
            }
        }
        return n;
    }
}
