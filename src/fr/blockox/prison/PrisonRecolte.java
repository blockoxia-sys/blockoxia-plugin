package fr.blockox.prison;

import fr.blockox.gems.GemsModule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** CE QUE RAPPORTE UN BLOC CASSE dans une mine, et la vente (etape 2).
 * - Objets « comme en vanilla » (une pioche en diamant sans enchantement), x Fortune, x10 au Loto, cuits par Auto-cuisson.
 * - Tokens : un peu de chance a chaque bloc (+ Chercheur de tokens). Aimant a essence : parfois 1 essence.
 * - Minerai d'emeraude rouge (ultra rare) : 1 GEMME, la monnaie de la boutique (Matheo, 01/12 : elle s'achete aussi en
 *   vrai argent et n'achete QUE des cosmetiques). Jamais de tokens ou de dollars changes en gemmes.
 * - Les objets vont : vendus tout de suite (Vente auto), sinon dans l'inventaire, sinon dans le sac a dos, sinon perdus.
 * - Les pouvoirs de la pioche (Explosion, Foreuse, Excavation, Casseur de mine) cassent d'autres blocs DE LA MEME MINE.
 * Regles de Mojang : tout ca se gagne en jouant, rien ne s'achete en vrai argent. */
final class PrisonRecolte {
    private static final int GOLD = 0xFFB320, GREEN = 0x55E08A, RED = 0xFF6A6A;
    /** L'outil "theorique" qui donne les objets : une pioche en diamant sans enchantement (decision n6). */
    private static final ItemStack OUTIL = new ItemStack(Material.DIAMOND_PICKAXE);
    /** Auto-cuisson : ce que donne le four. */
    private static final Map<Material, Material> CUIT = Map.of(Material.RAW_IRON, Material.IRON_INGOT,
            Material.RAW_GOLD, Material.GOLD_INGOT, Material.RAW_COPPER, Material.COPPER_INGOT,
            Material.ANCIENT_DEBRIS, Material.NETHERITE_SCRAP);
    /** Pour le Casseur de mine (on ne casse pas 40 000 blocs un par un) : ce que donne un bloc EN MOYENNE (vanilla). */
    private static final Map<Material, Object[]> MOYENNE = Map.ofEntries(
            Map.entry(Material.STONE, new Object[]{Material.COBBLESTONE, 1.0}),
            Map.entry(Material.DEEPSLATE, new Object[]{Material.COBBLED_DEEPSLATE, 1.0}),
            Map.entry(Material.COAL_ORE, new Object[]{Material.COAL, 1.0}),
            Map.entry(Material.COPPER_ORE, new Object[]{Material.RAW_COPPER, 3.5}),
            Map.entry(Material.IRON_ORE, new Object[]{Material.RAW_IRON, 1.0}),
            Map.entry(Material.GOLD_ORE, new Object[]{Material.RAW_GOLD, 1.0}),
            Map.entry(Material.REDSTONE_ORE, new Object[]{Material.REDSTONE, 4.5}),
            Map.entry(Material.LAPIS_ORE, new Object[]{Material.LAPIS_LAZULI, 6.5}),
            Map.entry(Material.DIAMOND_ORE, new Object[]{Material.DIAMOND, 1.0}),
            Map.entry(Material.EMERALD_ORE, new Object[]{Material.EMERALD, 1.0}),
            Map.entry(Material.NETHER_QUARTZ_ORE, new Object[]{Material.QUARTZ, 1.0}));

    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final GemsModule gems;
    private PrisonMines mines;
    private PrisonCaisses caisses;
    private final Map<UUID, Long> dernierSacPlein = new HashMap<>();

    PrisonRecolte(PrisonReglages reglages, PrisonJoueurs joueurs, GemsModule gems) {
        this.reglages = reglages;
        this.joueurs = joueurs;
        this.gems = gems;
    }

    void mines(PrisonMines mines) {
        this.mines = mines;
    }

    /** Etape 4 : pour donner les lootbox trouvees en minant. */
    void caisses(PrisonCaisses caisses) {
        this.caisses = caisses;
    }

    private static Component c(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    private static boolean tirage(double chance) {
        return chance > 0 && ThreadLocalRandom.current().nextDouble() < chance;
    }

    /** 2,3 -> 2 ou 3 (3 une fois sur trois) : garde la bonne moyenne sans virgule. */
    private static int arrondiHasard(double x) {
        int n = (int) Math.floor(x);
        return n + (ThreadLocalRandom.current().nextDouble() < x - n ? 1 : 0);
    }

    private int niv(PrisonJoueurs.Fiche f, String id) {
        return f.niveau(id);
    }

    private PrisonReglages.Amelioration am(String id) {
        return reglages.ameliorations.get(id);
    }

    /** Le multiplicateur de Fortune (1 + 0,5 par niveau) ; Marchand : 1 + 2,5 % par niveau. */
    double fortune(PrisonJoueurs.Fiche f) {
        PrisonReglages.Amelioration a = am("fortune");
        return 1 + (a == null ? 0 : a.parNiveau() * niv(f, "fortune"));
    }

    double marchand(PrisonJoueurs.Fiche f) {
        PrisonReglages.Amelioration a = am("marchand");
        return 1 + (a == null ? 0 : a.parNiveau() * niv(f, "marchand"));
    }

    /** Ce que rapporte une recolte en cours : objets, emeraudes, essence, et ce qui s'est passe (pour un seul message). */
    private static final class Butin {
        final Map<Material, Integer> objets = new EnumMap<>(Material.class);
        double tokens;
        long emeraudes;
        long essence;
        long blocs;
        boolean loto;
        /** Etape 4 : les lootbox trouvees (lootbox -> nombre). */
        final Map<String, Integer> lootbox = new HashMap<>();
    }

    // ---------- casser ----------
    /** Le joueur casse le bloc b (encore intact) dans la mine m. Le jeu le retire lui-meme ensuite (BlockBreakEvent). */
    void casser(Player p, Block b, Mine m) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        Butin butin = new Butin();
        recolter(f, b, butin);
        // Excavation (Matheo, 01/12) : a CHAQUE coup, un carre VERTICAL autour du bloc (2x2 au niveau 1 ... 7x7 au niveau 6),
        // face au joueur : il regarde vers le nord ou le sud -> le carre suit l'axe est-ouest, et inversement
        PrisonReglages.Amelioration excavation = am("excavation");
        int nivEx = niv(f, "excavation");
        if (excavation != null && nivEx > 0 && tirage(excavation.chanceAu(nivEx))) {
            int cote = (int) Math.round(excavation.tailleAu(nivEx));
            int debut = -(cote - 1) / 2;
            float yaw = ((p.getLocation().getYaw() % 360) + 360) % 360;
            boolean nordSud = yaw < 45 || yaw >= 315 || (yaw >= 135 && yaw < 225);
            List<Block> carre = new ArrayList<>();
            for (int h = debut; h < debut + cote; h++) {
                for (int dy = debut; dy < debut + cote; dy++) {
                    carre.add(nordSud ? b.getRelative(h, dy, 0) : b.getRelative(0, dy, h));
                }
            }
            casserAussi(f, b, m, carre, butin);
        }
        // Explosion (Matheo, 01/12) : a CHAQUE coup, des blocs AU HASARD dans une boule de rayon 3 ; seul leur NOMBRE monte
        // avec le niveau : 1 bloc au niveau 1 ... toute la boule au niveau max
        PrisonReglages.Amelioration explosion = am("explosion");
        int nivExp = niv(f, "explosion");
        if (explosion != null && nivExp > 0 && tirage(explosion.chanceAu(nivExp))) {
            int r = (int) Math.round(explosion.tailleAu(nivExp));
            int boulePleine = 0;
            List<Block> boule = new ArrayList<>();
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if ((dx == 0 && dy == 0 && dz == 0) || dx * dx + dy * dy + dz * dz > r * r + r) {
                            continue;
                        }
                        boulePleine++;
                        Block x = b.getRelative(dx, dy, dz);
                        if (m.contient(x) && !x.getType().isAir()) {
                            boule.add(x);
                        }
                    }
                }
            }
            // le nombre vise compte sur la boule PLEINE (meme progression partout, meme au bord de la mine)
            int combien = explosion.max() <= 1 || nivExp >= explosion.max() ? boulePleine
                    : (int) Math.round(1 + (boulePleine - 1) * (nivExp - 1) / (double) (explosion.max() - 1));
            Collections.shuffle(boule, ThreadLocalRandom.current());
            casserAussi(f, b, m, boule.subList(0, Math.max(0, Math.min(boule.size(), combien))), butin);
        }
        // les pouvoirs rares : un seul par coup
        PrisonReglages.Amelioration casseur = am("casseur-de-mine"), foreuse = am("foreuse");
        if (casseur != null && tirage(casseur.chanceAu(niv(f, "casseur-de-mine")))) {
            casseurDeMine(p, f, m, butin);
        } else if (foreuse != null && tirage(foreuse.chanceAu(niv(f, "foreuse")))) {
            List<Block> couche = new ArrayList<>();
            for (int x = m.x1; x <= m.x2; x++) {
                for (int z = m.z1; z <= m.z2; z++) {
                    couche.add(b.getWorld().getBlockAt(x, b.getY(), z));
                }
            }
            casserAussi(f, b, m, couche, butin);
            effet(p, b.getLocation(), "FOREUSE !", Sound.BLOCK_GRINDSTONE_USE);
        }
        livrer(p, f, butin);
    }

    /** Casse les blocs de la liste qui sont DANS la mine (sauf celui que le joueur casse deja), et les recolte. */
    private void casserAussi(PrisonJoueurs.Fiche f, Block principal, Mine m, List<Block> blocs, Butin butin) {
        for (Block x : blocs) {
            if (x.equals(principal) || !m.contient(x) || x.getType().isAir()) {
                continue;
            }
            recolter(f, x, butin);
            x.setType(Material.AIR, false);
        }
    }

    /** Les tokens qu'un bloc rapporte EN MOYENNE : la chance de base x (1 + Chercheur de tokens). */
    private double tokensParBloc(PrisonJoueurs.Fiche f) {
        PrisonReglages.Amelioration a = am("token-finder");
        // + les reliques de tokens (etape 3)
        return reglages.chanceToken * (1 + (a == null ? 0 : a.parNiveau() * niv(f, "token-finder")) + reglages.relique(f.id, f, "tokens"))
                * f.boost("tokens") * (1 + reglages.bonusPet(f, "tokens"));
    }

    /** Le bloc chanceux : quelle lootbox (tiree selon les poids de bloc-chanceux.lootbox). */
    private String tirerLootbox() {
        int total = 0;
        for (int w : reglages.lootboxChanceux.values()) {
            total += Math.max(0, w);
        }
        if (total <= 0) {
            return null;
        }
        int t = ThreadLocalRandom.current().nextInt(total);
        for (Map.Entry<String, Integer> e : reglages.lootboxChanceux.entrySet()) {
            t -= Math.max(0, e.getValue());
            if (t < 0) {
                return e.getKey();
            }
        }
        return null;
    }

    /** Ajoute au butin ce que rapporte UN bloc (sans le casser). */
    private void recolter(PrisonJoueurs.Fiche f, Block b, Butin butin) {
        butin.blocs++;
        butin.tokens += tokensParBloc(f);
        PrisonReglages.Amelioration essence = am("aimant-essence");
        if (essence != null && tirage(essence.chanceAu(niv(f, "aimant-essence")) * (1 + reglages.relique(f.id, f, "essence")) * (1 + reglages.bonusPet(f, "essence")))) {
            butin.essence++;
        }
        // etape 4 : les LOOTBOX. Le bloc chanceux en donne toujours une ; sinon chaque bloc a une petite chance par lootbox
        if (b.getType() == reglages.blocChanceux) {
            String lb = tirerLootbox();
            if (lb != null) {
                butin.lootbox.merge(lb, 1, Integer::sum);
            }
            return;
        }
        PrisonReglages.Amelioration bf = am("boxfinder");
        double plus = (1 + (bf == null ? 0 : bf.parNiveau() * niv(f, "boxfinder"))) * (1 + reglages.bonusPet(f, "lootbox"));
        for (Map.Entry<String, Double> e : reglages.lootboxMinage.entrySet()) {
            if (tirage(e.getValue() * plus)) {
                butin.lootbox.merge(e.getKey(), 1, Integer::sum);
            }
        }
        if (b.getType() == reglages.blocEmeraude) {
            butin.emeraudes++;
            return;
        }
        double fois = fortune(f);
        PrisonReglages.Amelioration loto = am("loto");
        if (loto != null && tirage(loto.chanceAu(niv(f, "loto")))) {
            fois *= loto.gain();
            butin.loto = true;
        }
        boolean cuire = niv(f, "auto-cuisson") > 0;
        for (ItemStack it : b.getDrops(OUTIL)) {
            Material type = cuire ? CUIT.getOrDefault(it.getType(), it.getType()) : it.getType();
            int n = arrondiHasard(it.getAmount() * fois);
            if (n > 0) {
                butin.objets.merge(type, n, Integer::sum);
            }
        }
    }

    /** Le Casseur de mine : on ne casse pas les blocs un par un (trop lourd) ; le joueur recoit la valeur MOYENNE de ce
     * qui restait dans la mine, puis la mine se remplit (decision n18). */
    private void casseurDeMine(Player p, PrisonJoueurs.Fiche f, Mine m, Butin butin) {
        PrisonReglages.TypeMine type = reglages.types.get(m.lettre);
        if (type == null) {
            return;
        }
        long restant = Math.max(0, m.total() - m.vides);
        int somme = 0;
        double valeur = 0;
        for (Map.Entry<Material, Integer> e : type.blocs().entrySet()) {
            somme += e.getValue();
            Object[] moy = MOYENNE.getOrDefault(e.getKey(), new Object[]{e.getKey(), 1.0});
            Material objet = (Material) moy[0];
            if (niv(f, "auto-cuisson") > 0) {
                objet = CUIT.getOrDefault(objet, objet);
            }
            valeur += e.getValue() * reglages.prix.getOrDefault(objet, 0.0) * (double) moy[1];
        }
        if (somme == 0) {
            return;
        }
        double gain = restant * valeur / somme * fortune(f) * marchand(f) * (1 + reglages.relique(f.id, f, "dollars"))
                * f.boost("dollars") * (1 + reglages.bonusPet(f, "dollars"));
        f.dollars += gain;
        f.gagnesDollars += gain;
        butin.tokens += restant * tokensParBloc(f);
        butin.emeraudes += arrondiHasard(restant * reglages.chanceEmeraude);
        butin.blocs += restant;
        Component annonce = c(p.getName() + " a cassé TOUTE la mine " + m.lettre + " ! (+" + reglages.argent(gain) + ")", GOLD);
        for (Player autre : p.getWorld().getPlayers()) {
            autre.sendMessage(annonce);
        }
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.4f);
        mines.remplir(m);
    }

    private static void effet(Player p, Location l, String mot, Sound son) {
        p.sendActionBar(c(mot, GOLD));
        p.playSound(l, son, 0.7f, 1.1f);
    }

    /** Donne le butin : vente auto, sinon inventaire, puis sac, puis perdu (avec « Sac plein ! »). */
    private void livrer(Player p, PrisonJoueurs.Fiche f, Butin butin) {
        f.blocs += butin.blocs;
        if (butin.essence > 0) {
            f.essence += butin.essence;
            f.gagnesEssence += butin.essence;
        }
        if (butin.tokens > 0) {
            int n = arrondiHasard(butin.tokens);
            if (n > 0) {
                f.tokens += n;
                f.gagnesTokens += n;
                p.sendActionBar(c("+" + n + " ● token" + (n > 1 ? "s" : ""), PrisonTableau.TOKEN));
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.6f);
            }
        }
        if (butin.emeraudes > 0) {
            // ultra rare : on le fete
            long n = butin.emeraudes;
            gems.change(p, n, "Prison : minerai d'emeraude rouge");
            p.showTitle(net.kyori.adventure.title.Title.title(c("◆ ÉMERAUDE ROUGE !", PrisonTableau.EMERAUDE),
                    c("+" + n + " émeraude" + (n > 1 ? "s" : "") + " rouge" + (n > 1 ? "s" : ""), 0xF2F2F6)));
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.5f);
        }
        if (!butin.lootbox.isEmpty() && caisses != null) {
            StringBuilder quoi = new StringBuilder();
            butin.lootbox.forEach((k, n) -> {
                caisses.donnerLootbox(p, k, n);
                PrisonReglages.Caisse ca = reglages.caisses.get(k);
                quoi.append(quoi.length() > 0 ? ", " : "").append(n > 1 ? n + " × " : "").append(ca == null ? k : ca.nom());
            });
            p.sendMessage(c("Tu trouves : " + quoi + " ! (clic droit pour l'ouvrir)", GOLD));
            p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.7f, 1.4f);
        }
        if (butin.loto) {
            p.sendActionBar(c("LOTO ! Ce bloc vaut 10 fois plus !", GOLD));
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.6f);
        }
        if (niv(f, "vente-auto") > 0) {
            double gain = 0;
            for (Map.Entry<Material, Integer> e : butin.objets.entrySet()) {
                gain += prixVente(f, e.getKey()) * e.getValue();
            }
            f.dollars += gain;
            f.gagnesDollars += gain;
            joueurs.change();
            return;
        }
        boolean perdu = false;
        PlayerInventory inv = p.getInventory();
        int capacite = f.sac <= 0 || reglages.sacCapacite.isEmpty() ? 0
                : reglages.sacCapacite.get(Math.min(f.sac, reglages.sacCapacite.size()) - 1);
        int dansSac = f.dansLeSac();
        for (Map.Entry<Material, Integer> e : butin.objets.entrySet()) {
            int reste = 0;
            int n = e.getValue();
            // par paquets de 64 au plus (addItem coupe deja, mais on evite les tres gros paquets)
            while (n > 0) {
                int paquet = Math.min(n, e.getKey().getMaxStackSize());
                n -= paquet;
                for (ItemStack r : inv.addItem(new ItemStack(e.getKey(), paquet)).values()) {
                    reste += r.getAmount();
                }
            }
            if (reste > 0) {
                int place = Math.max(0, capacite - dansSac);
                int mis = Math.min(place, reste);
                if (mis > 0) {
                    f.contenuSac.merge(e.getKey(), mis, Integer::sum);
                    dansSac += mis;
                }
                if (reste > mis) {
                    perdu = true;
                }
            }
        }
        joueurs.change();
        if (perdu) {
            long now = System.currentTimeMillis();
            if (now - dernierSacPlein.getOrDefault(p.getUniqueId(), 0L) >= 10_000) {
                dernierSacPlein.put(p.getUniqueId(), now);
                p.showTitle(net.kyori.adventure.title.Title.title(Component.empty(),
                        c(capacite > 0 ? "Sac plein ! Vends avec /vendre" : reglages.texte("sac-plein"), RED)));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
            }
        }
    }

    // ---------- vendre ----------
    /** Le prix d'un objet pour ce joueur (bonus Marchand et reliques de dollars compris) ; 0 = ne se vend pas. */
    double prixVente(PrisonJoueurs.Fiche f, Material m) {
        return reglages.prix.getOrDefault(m, 0.0) * marchand(f) * (1 + reglages.relique(f.id, f, "dollars")) * f.boost("dollars")
                * (1 + reglages.bonusPet(f, "dollars"));
    }

    /** /vendre : l'inventaire (ou seulement la main) ET le sac a dos. Un objet avec un nom (la pioche...) ne se vend jamais. */
    void vendre(Player p, boolean main) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        PlayerInventory inv = p.getInventory();
        double gain = 0;
        long objets = 0;
        ItemStack[] contenu = inv.getStorageContents();
        for (int i = 0; i < contenu.length; i++) {
            ItemStack it = contenu[i];
            if (it == null || (main && i != inv.getHeldItemSlot()) || it.hasItemMeta()) {
                continue;
            }
            double prix = prixVente(f, it.getType());
            if (prix <= 0) {
                continue;
            }
            gain += prix * it.getAmount();
            objets += it.getAmount();
            inv.setItem(i, null);
        }
        if (!main) {
            for (Map.Entry<Material, Integer> e : new ArrayList<>(f.contenuSac.entrySet())) {
                double prix = prixVente(f, e.getKey());
                if (prix > 0) {
                    gain += prix * e.getValue();
                    objets += e.getValue();
                    f.contenuSac.remove(e.getKey());
                }
            }
        }
        if (objets == 0) {
            p.sendMessage(c(reglages.texte("rien-a-vendre"), 0x9A9AA8));
            return;
        }
        f.dollars += gain;
        f.gagnesDollars += gain;
        joueurs.change();
        p.sendMessage(c(reglages.texte("vendu", "objets", PrisonReglages.nombre(objets), "gain", reglages.argent(gain)), GREEN));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
    }

    /** La place dans le sac (pour le tableau) : "123 / 500", ou null s'il n'y a pas de sac. */
    String sac(PrisonJoueurs.Fiche f) {
        if (f.sac <= 0 || reglages.sacCapacite.isEmpty()) {
            return null;
        }
        int cap = reglages.sacCapacite.get(Math.min(f.sac, reglages.sacCapacite.size()) - 1);
        return PrisonReglages.nombre(f.dansLeSac()) + " / " + PrisonReglages.nombre(cap);
    }
}
