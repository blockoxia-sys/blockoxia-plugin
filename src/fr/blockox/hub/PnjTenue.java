package fr.blockox.hub;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Mannequin;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** LA TENUE DES PNJ (Meox, 02/12 : "les personnages de Blockoxia, mets-les dans le serveur ; un gros sac a dos 3D
 * accroche derriere Leon le Guide").
 * - Le SKIN : rangé dans NOTRE pack (assets/blockoxia/textures/entity/pnj/<nom>.png, fait par
 *   outils/personnages/faire_persos.py). Le profil du mannequin pointe dessus ("skin patch" de la 26.x) : pas de compte
 *   Mojang a creer. Sans le pack, le joueur voit le skin par defaut (celui du UUID).
 * - Le SAC A DOS : un modele du pack (blockoxia:sac_a_dos, Blockoxia_Pack/modeles_deco/sac_a_dos.py) dans une entite
 *   d'affichage collee au dos du PNJ. Le PNJ tourne (il regarde les joueurs) : follow() recale le sac sur son corps,
 *   avec un glissement doux (teleport duration). */
public final class PnjTenue {
    private PnjTenue() {
    }

    /** Le profil d'un PNJ : son UUID (le skin par defaut sans pack) et son skin du pack. */
    public static ResolvableProfile profile(UUID uuid, String skin) {
        ResolvableProfile.Builder b = ResolvableProfile.resolvableProfile().uuid(uuid);
        if (skin != null) {
            b.skinPatch(p -> p.body(Key.key("blockoxia", "entity/pnj/" + skin)).model(PlayerTextures.SkinModel.CLASSIC));
        }
        return b.build();
    }

    /** Pose le sac a dos dans le dos du mannequin (meme cle que le PNJ : retire avec lui au redemarrage). */
    public static ItemDisplay backpack(Mannequin m, NamespacedKey tag, String value) {
        return backpack(m, tag, value, "sac_a_dos");
    }

    /** Pose un sac du pack (n'importe lequel : sac_a_dos, sac_prison_1..10...) dans le dos du mannequin. */
    public static ItemDisplay backpack(Mannequin m, NamespacedKey tag, String value, String model) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("blockoxia", model));
        item.setItemMeta(meta);
        return m.getWorld().spawn(place(m), ItemDisplay.class, d -> {
            d.setItemStack(item);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.setViewRange(1.0f);
            d.setTeleportDuration(4);
            // le modele : son bas a y 4 (unites de Blockbench) ; on le monte au niveau du dos (0,875 bloc)
            d.setTransformation(new Transformation(new Vector3f(0, 0.875f, 0), new Quaternionf(), new Vector3f(1, 1, 1),
                    new Quaternionf()));
            d.getPersistentDataContainer().set(tag, PersistentDataType.STRING, value);
        });
    }

    /** Recale le sac sur le corps du PNJ (a appeler apres chaque rotation). */
    public static void follow(ItemDisplay bag, Mannequin m) {
        if (bag != null && bag.isValid() && m.isValid()) {
            Location to = place(m);
            Location now = bag.getLocation();
            if (Math.abs(now.getYaw() - to.getYaw()) > 0.5f) {
                bag.teleport(to);
            }
        }
    }

    /** Le sac a la place du PNJ, tourne comme son CORPS + 180 degres : le devant du modele (son nord) part derriere
     * le PNJ, comme la banniere des podiums (le jeu fait faire un demi-tour aux item displays). */
    private static Location place(Mannequin m) {
        Location l = m.getLocation().clone();
        l.setYaw(m.getBodyYaw() + 180f);
        l.setPitch(0f);
        return l;
    }
}
