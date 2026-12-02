package fr.blockox.prison;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** ETAPE 7 : LA ZONE AFK (decision n13 : « comme quand on mine, mais en moins grande quantite »).
 * - /afk : on y va. Chaque minute passee dans la zone rapporte une PART des dollars de son rang (10 %), et un peu de tokens
 *   et d'essence. Ces gains ne comptent pas pour les quetes de relique (sinon on les finirait sans jouer).
 * - La zone se pose avec /prisonadmin afk creer (les 2 coins choisis comme pour une mine) ; afk-test en construit une. */
final class PrisonAfk {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, GREEN = 0x55E08A;

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final File file;
    private Mine zone;
    private int secondes;

    PrisonAfk(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
        this.file = new File(plugin.getDataFolder(), "prison-afk.yml");
    }

    void enable() {
        YamlConfiguration d = YamlConfiguration.loadConfiguration(file);
        List<Integer> a = d.getIntegerList("a"), b = d.getIntegerList("b");
        List<Double> r = d.getDoubleList("arrivee");
        if (a.size() >= 3 && b.size() >= 3) {
            zone = new Mine("AFK", d.getString("monde", reglages.monde), a.get(0), a.get(1), a.get(2), b.get(0), b.get(1), b.get(2),
                    r.size() >= 5 ? new Location(null, r.get(0), r.get(1), r.get(2), r.get(3).floatValue(), r.get(4).floatValue()) : null);
        }
        // chaque seconde : le message ; chaque minute : les gains
        Bukkit.getScheduler().runTaskTimer(plugin, this::seconde, 100L, 20L);
    }

    private static Component c(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    /** Cree (ou remplace) la zone AFK entre deux coins, avec un point d'arrivee. */
    void creer(Location a, Location b, Location arrivee) {
        zone = new Mine("AFK", a.getWorld().getName(), a.getBlockX(), a.getBlockY(), a.getBlockZ(), b.getBlockX(), b.getBlockY(),
                b.getBlockZ(), arrivee);
        YamlConfiguration d = new YamlConfiguration();
        d.set("monde", zone.monde);
        d.set("a", List.of(zone.x1, zone.y1, zone.z1));
        d.set("b", List.of(zone.x2, zone.y2, zone.z2));
        d.set("arrivee", List.of(arrivee.getX(), arrivee.getY(), arrivee.getZ(), (double) arrivee.getYaw(), (double) arrivee.getPitch()));
        try {
            d.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("prison-afk.yml non sauvegarde : " + e.getMessage());
        }
    }

    /** /prisonadmin afk-test : une ZONE AFK A PART (Matheo, 01/12 : « une zone dediee aux gens AFK »), loin des mines, des
     * caisses et du spawn : une grande salle fermee de 25 x 25. L'ancienne petite salle d'a cote des caisses est enlevee. */
    void salleDeTest(World w, Runnable fini) {
        // l'ancienne petite salle (1re version) : on la vide
        for (int x = 24; x <= 36; x++) {
            for (int z = -20; z <= -9; z++) {
                for (int y = 120; y <= 125; y++) {
                    w.getBlockAt(x, y, z).setType(Material.AIR, false);
                }
            }
        }
        final int x1 = -72, z1 = -72, x2 = -48, z2 = -48, sol = 120, haut = 127;
        // les morceaux de monde charges en arriere-plan d'abord (sinon le serveur bloque)
        new Mine("AFK", w.getName(), x1, sol, z1, x2, haut, z2, null).chargerPuis(plugin, w, 1, () -> {
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean bord = x == x1 || x == x2 || z == z1 || z == z2;
                    boolean coin = (x == x1 || x == x2) && (z == z1 || z == z2);
                    for (int y = sol; y <= haut; y++) {
                        Material m;
                        if (y == sol) {
                            // un sol en damier mousse / herbe, plus doux qu'une mine
                            m = bord ? Material.POLISHED_DEEPSLATE : ((x + z) % 2 == 0 ? Material.MOSS_BLOCK : Material.GRASS_BLOCK);
                        } else if (y == haut) {
                            m = bord ? Material.POLISHED_DEEPSLATE : ((x - x1) % 6 == 3 && (z - z1) % 6 == 3 ? Material.SEA_LANTERN
                                    : Material.TINTED_GLASS);
                        } else if (coin) {
                            m = Material.POLISHED_DEEPSLATE;
                        } else if (bord) {
                            m = Material.GLASS;
                        } else {
                            m = Material.AIR;
                        }
                        w.getBlockAt(x, y, z).setType(m, false);
                    }
                }
            }
            // quelques bancs (escaliers) le long des murs, pour l'ambiance
            for (int z = z1 + 3; z <= z2 - 3; z += 4) {
                w.getBlockAt(x1 + 1, sol + 1, z).setType(Material.OAK_STAIRS, false);
                w.getBlockAt(x2 - 1, sol + 1, z).setType(Material.OAK_STAIRS, false);
            }
            creer(new Location(w, x1 + 1, sol + 1, z1 + 1), new Location(w, x2 - 1, haut - 1, z2 - 1),
                    new Location(w, (x1 + x2) / 2.0 + 0.5, sol + 1, (z1 + z2) / 2.0 + 0.5, 0f, 0f));
            if (fini != null) {
                fini.run();
            }
        });
    }

    /** Le panneau flottant au milieu de la zone AFK. */
    private TextDisplay panneau;

    private void panneau() {
        World w = zone == null ? null : Bukkit.getWorld(zone.monde);
        if (w == null || zone.arrivee == null) {
            return;
        }
        Location l = new Location(w, zone.arrivee.getX(), zone.arrivee.getY() + 3, zone.arrivee.getZ());
        if (!w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) {
            return;
        }
        if (panneau == null || !panneau.isValid()) {
            panneau = w.spawn(l, TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setBillboard(Display.Billboard.CENTER);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2f, 2f, 2f), new AxisAngle4f()));
            });
        } else if (!panneau.getWorld().equals(w) || panneau.getLocation().distanceSquared(l) > 1) {
            // la zone a ete deplacee (/prisonadmin afk creer) : le panneau la suit
            panneau.teleport(l);
        }
        panneau.text(c("ZONE AFK", GOLD).decorate(net.kyori.adventure.text.format.TextDecoration.BOLD)
                .append(Component.newline())
                .append(c("Reste ici : tu gagnes un peu chaque minute,", 0xF2F2F6))
                .append(Component.newline())
                .append(c("même sans jouer. Miner rapporte bien plus !", GRAY)));
    }

    void disable() {
        if (panneau != null && panneau.isValid()) {
            panneau.remove();
        }
    }

    void commande(Player p) {
        World w = zone == null ? null : Bukkit.getWorld(zone.monde);
        if (w == null || zone.arrivee == null) {
            p.sendMessage(c("La zone AFK n'est pas encore construite.", GRAY));
            return;
        }
        Location l = zone.arrivee.clone();
        l.setWorld(w);
        p.teleport(l);
        p.sendMessage(c("Zone AFK : tu gagnes un peu, même sans miner. Miner rapporte bien plus !", GOLD));
    }

    private boolean dedans(Player p) {
        return zone != null && zone.dedans(p.getLocation(), 0);
    }

    private static long arrondi(double x) {
        long n = (long) Math.floor(x);
        return n + (ThreadLocalRandom.current().nextDouble() < x - n ? 1 : 0);
    }

    private void seconde() {
        if (zone == null) {
            return;
        }
        secondes++;
        if (secondes % 5 == 0) {
            panneau();
        }
        boolean minute = secondes % 60 == 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!dedans(p)) {
                continue;
            }
            PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
            double parMinute = reglages.gainParMinute(f.rang, f.prestige) * reglages.afkPart;
            if (minute) {
                // PAS dans gagnes* : la zone AFK ne fait pas avancer les quetes de relique
                f.dollars += parMinute;
                long tokens = arrondi(reglages.afkTokens), essence = arrondi(reglages.afkEssence);
                f.tokens += tokens;
                f.essence += essence;
                joueurs.change();
                p.sendMessage(c("Zone AFK : +" + reglages.argent(parMinute) + (tokens > 0 ? ", +" + tokens + " token" + (tokens > 1 ? "s" : "") : "")
                        + (essence > 0 ? ", +" + essence + " essence" : ""), GREEN));
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, 1.6f);
            } else if (secondes % 5 == 0) {
                p.sendActionBar(c("Zone AFK · +" + reglages.argent(parMinute) + " par minute · prochain gain dans "
                        + (60 - secondes % 60) + " s", GRAY));
            }
        }
    }
}
