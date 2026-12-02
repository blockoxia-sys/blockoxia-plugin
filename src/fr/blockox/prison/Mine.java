package fr.blockox.prison;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

/** Une mine posee dans le monde : une boite (deux coins), le point d'arrivee, et ce qu'on y a deja casse.
 * Ses blocs et ses temps viennent de son modele (PrisonReglages.TypeMine, meme lettre). */
final class Mine {
    /** Blocs poses par tick pendant un remplissage : assez pour finir vite, assez peu pour ne pas faire laguer. */
    private static final int PAR_TICK = 8000;

    final String lettre;
    final String monde;
    final int x1, y1, z1, x2, y2, z2;
    Location arrivee;
    /** Les cases VIDES de la mine, mesurees dans le monde (pas les coups de pioche) : tout ce qui a disparu compte,
     * pioche, creatif, commande, explosion... (Matheo, 01/12). Mis a jour par PrisonMines.mesurer(). */
    volatile long vides;
    volatile boolean mesureEnCours;
    long dernierRemplissage;
    /** -1 = pas de compte a rebours ; sinon les secondes avant le remplissage. */
    int rebours = -1;
    /** Lu aussi par le comptage en arriere-plan : volatile. */
    volatile boolean enCours;

    Mine(String lettre, String monde, int ax, int ay, int az, int bx, int by, int bz, Location arrivee) {
        this.lettre = lettre;
        this.monde = monde;
        this.x1 = Math.min(ax, bx);
        this.y1 = Math.min(ay, by);
        this.z1 = Math.min(az, bz);
        this.x2 = Math.max(ax, bx);
        this.y2 = Math.max(ay, by);
        this.z2 = Math.max(az, bz);
        this.arrivee = arrivee;
    }

    long total() {
        return (long) (x2 - x1 + 1) * (y2 - y1 + 1) * (z2 - z1 + 1);
    }

    double partMinee() {
        return Math.min(1.0, vides / (double) total());
    }

    boolean contient(Block b) {
        return b.getWorld().getName().equals(monde) && b.getX() >= x1 && b.getX() <= x2 && b.getY() >= y1 && b.getY() <= y2
                && b.getZ() >= z1 && b.getZ() <= z2;
    }

    /** Compte les cases vides de la mine dans le monde. Sur le fil principal : une photo (ChunkSnapshot) de chaque
     * morceau de monde, rapide ; le comptage (jusqu'a 40 000 cases) se fait a cote, pour ne pas faire laguer.
     * Si un morceau de la mine n'est pas charge, personne n'y est : on garde la derniere mesure. */
    void mesurer(JavaPlugin plugin) {
        World w = Bukkit.getWorld(monde);
        if (w == null || enCours || mesureEnCours) {
            return;
        }
        Map<Long, ChunkSnapshot> photos = new HashMap<>();
        for (int cx = x1 >> 4; cx <= x2 >> 4; cx++) {
            for (int cz = z1 >> 4; cz <= z2 >> 4; cz++) {
                if (!w.isChunkLoaded(cx, cz)) {
                    return;
                }
                photos.put(((long) cx << 32) | (cz & 0xFFFFFFFFL), w.getChunkAt(cx, cz).getChunkSnapshot(false, false, false));
            }
        }
        mesureEnCours = true;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            long n = 0;
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    ChunkSnapshot c = photos.get(((long) (x >> 4) << 32) | ((z >> 4) & 0xFFFFFFFFL));
                    for (int y = y1; y <= y2; y++) {
                        if (c.getBlockType(x & 15, y, z & 15).isAir()) {
                            n++;
                        }
                    }
                }
            }
            // une mesure prise pendant un remplissage serait fausse : on la jette
            if (!enCours) {
                vides = n;
            }
            mesureEnCours = false;
        });
    }

    /** Dans la mine ou juste au-dessus (on tombe dedans au remplissage sinon). */
    boolean dedans(Location l, int marge) {
        return l.getWorld() != null && l.getWorld().getName().equals(monde) && l.getX() >= x1 - marge && l.getX() < x2 + 1 + marge
                && l.getY() >= y1 - 1 && l.getY() < y2 + 3 + marge && l.getZ() >= z1 - marge && l.getZ() < z2 + 1 + marge;
    }

    /** Charge les morceaux de monde (chunks) de la mine EN ARRIERE-PLAN, les garde charges, puis lance l'action.
     * Sans ca, poser des blocs dans un chunk pas charge bloque le serveur (vu le 01/12 : 10 s de blocage). */
    void chargerPuis(JavaPlugin plugin, World w, int marge, Runnable action) {
        List<CompletableFuture<Chunk>> attente = new ArrayList<>();
        for (int cx = (x1 - marge) >> 4; cx <= (x2 + marge) >> 4; cx++) {
            for (int cz = (z1 - marge) >> 4; cz <= (z2 + marge) >> 4; cz++) {
                attente.add(w.getChunkAtAsync(cx, cz));
            }
        }
        CompletableFuture.allOf(attente.toArray(new CompletableFuture[0])).whenComplete((ok, err) -> Bukkit.getScheduler().runTask(plugin, () -> {
            for (CompletableFuture<Chunk> f : attente) {
                Chunk c = f.getNow(null);
                if (c != null) {
                    c.addPluginChunkTicket(plugin);
                }
            }
            action.run();
        }));
    }

    /** Rend les chunks gardes par chargerPuis (le jeu peut de nouveau les decharger). */
    void lacher(JavaPlugin plugin, World w, int marge) {
        for (int cx = (x1 - marge) >> 4; cx <= (x2 + marge) >> 4; cx++) {
            for (int cz = (z1 - marge) >> 4; cz <= (z2 + marge) >> 4; cz++) {
                w.removePluginChunkTicket(cx, cz, plugin);
            }
        }
    }

    /** Remplit la mine avec ses blocs (tires au hasard selon leurs poids). Les joueurs dedans vont au point d'arrivee.
     * rares : les blocs rares (minerai d'emeraude rouge, bloc chanceux), chacun pose a la place d'un bloc avec sa
     * (toute petite) chance. */
    void remplir(JavaPlugin plugin, PrisonReglages.TypeMine type, Map<Material, Double> rares, Runnable fini) {
        World w = Bukkit.getWorld(monde);
        if (w == null || enCours) {
            return;
        }
        enCours = true;
        chargerPuis(plugin, w, 0, () -> poser(plugin, w, type, rares, fini));
    }

    private void poser(JavaPlugin plugin, World w, PrisonReglages.TypeMine type, Map<Material, Double> rares, Runnable fini) {
        final Material[] rareBloc = rares.keySet().toArray(new Material[0]);
        final double[] rareChance = new double[rareBloc.length];
        for (int r = 0; r < rareBloc.length; r++) {
            rareChance[r] = rares.get(rareBloc[r]);
        }
        for (Player p : w.getPlayers()) {
            if (dedans(p.getLocation(), 0) && arrivee != null) {
                p.teleport(arrivee);
            }
        }
        Material[] blocs = type.blocs().keySet().toArray(new Material[0]);
        int[] cumul = new int[blocs.length];
        int somme = 0;
        int i = 0;
        for (Map.Entry<Material, Integer> e : type.blocs().entrySet()) {
            somme += e.getValue();
            cumul[i++] = somme;
        }
        final int total = somme;
        final int sx = x2 - x1 + 1, sz = z2 - z1 + 1, sy = y2 - y1 + 1;
        final long n = (long) sx * sy * sz;
        new BukkitRunnable() {
            long pos;

            @Override
            public void run() {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                long fin = Math.min(n, pos + PAR_TICK);
                for (; pos < fin; pos++) {
                    // de bas en haut : la surface (ce que voient les joueurs) est posee en dernier
                    int y = (int) (pos / ((long) sx * sz));
                    int reste = (int) (pos % ((long) sx * sz));
                    int x = reste / sz, z = reste % sz;
                    Material rare = null;
                    for (int r = 0; r < rareBloc.length && rare == null; r++) {
                        if (rareChance[r] > 0 && rnd.nextDouble() < rareChance[r]) {
                            rare = rareBloc[r];
                        }
                    }
                    if (rare != null) {
                        w.getBlockAt(x1 + x, y1 + y, z1 + z).setType(rare, false);
                        continue;
                    }
                    int t = rnd.nextInt(total), k = 0;
                    while (cumul[k] <= t) {
                        k++;
                    }
                    w.getBlockAt(x1 + x, y1 + y, z1 + z).setType(blocs[k], false);
                }
                if (pos >= n) {
                    cancel();
                    lacher(plugin, w, 0);
                    vides = 0;
                    dernierRemplissage = System.currentTimeMillis();
                    rebours = -1;
                    enCours = false;
                    if (fini != null) {
                        fini.run();
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
}
