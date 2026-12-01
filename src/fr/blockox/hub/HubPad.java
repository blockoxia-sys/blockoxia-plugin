package fr.blockox.hub;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/** Les JUMP PADS du hub (Meox, 01/12 : "il y a aussi les jump pads, super important", comme sur Paladium : on ne marche
 * pas 100 blocs pour aller voir un PNJ). On marche sur une plaque d'or, on est projete en arc jusqu'au pad suivant.
 * - Les pads sont dans jump-pads.yml : ou sont les pieds, le rayon, vers quels pads ils envoient. Ajouter un pad = une
 *   ligne, sans toucher au code (la plaque d'or se pose a la main ou par le datapack du hub).
 * - Un pad envoie LA OU LE JOUEUR REGARDE (Meox, 01/12) : vers le pad le mieux aligne avec son regard (ceux de sa
 *   liste, ou tout pad a moins de 70 blocs qu'il regarde vraiment) ; une allee marche donc dans les deux sens. Aucun
 *   pad devant lui : un bond droit devant.
 * - Un pad au milieu d'une allee relance tout de suite : on enchaine les sauts.
 * - La trajectoire est calculee sur la physique du jeu (gravite 0.08 puis freinage 0.98 en hauteur, freinage 0.91 a
 *   l'horizontale, a chaque tick) : on atterrit sur la cible. Si le joueur se deporte en vol (touches), l'arrivee compte
 *   quand meme jusqu'a 9 blocs, et le saut suivant repart de la ou il a atterri.
 * Pas de degats de chute ni de mort dans le vide au hub (DeluxeHub). */
public final class HubPad implements Listener {
    private static final String WORLD = "hub";
    private static final double MAX_SPEED = 5.0;    // blocs par tick a l'horizontale (l'ancien pad lancait deja a 5)
    private static final double MAX_UP = 3.5;
    private static final double ARRIVAL = 9.0;      // un atterrissage a moins de 9 blocs de la cible compte comme arrive
    private static final long COOLDOWN_MS = 600;

    private record Pad(String id, double x, double y, double z, double radius, List<String> to) {
        Vector feet() {
            return new Vector(x + 0.5, y, z + 0.5);
        }
    }

    private record Flight(Pad target, Vector dir) {
    }

    private final JavaPlugin plugin;
    private final File file;
    private final Map<String, Pad> pads = new LinkedHashMap<>();
    private final Map<UUID, String> standing = new HashMap<>();
    private final Map<UUID, Flight> flying = new HashMap<>();
    private final Map<UUID, Long> last = new HashMap<>();

    public HubPad(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "jump-pads.yml");
    }

    public void enable() {
        load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // chaque pad "respire" (des etincelles qui montent) pour qu'on le reconnaisse de loin, seulement si quelqu'un
        // est assez pres pour le voir
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            World w = Bukkit.getWorld(WORLD);
            if (w == null || w.getPlayers().isEmpty()) {
                return;
            }
            for (Pad pad : pads.values()) {
                if (pad.to().isEmpty()) {
                    continue;
                }
                Location c = new Location(w, pad.x() + 0.5, pad.y() + 0.1, pad.z() + 0.5);
                if (w.getNearbyPlayers(c, 40).isEmpty()) {
                    continue;
                }
                double s = Math.max(0.3, pad.radius() * 0.5);
                w.spawnParticle(Particle.END_ROD, c, 3, s, 0.1, s, 0.03);
                w.spawnParticle(Particle.CLOUD, c, 1, s, 0.05, s, 0.01);
            }
        }, 40L, 10L);
    }

    // ---------- les reglages ----------

    private void load() {
        if (!file.exists()) {
            try {
                Files.createDirectories(file.getParentFile().toPath());
                Files.writeString(file.toPath(), DEFAULTS, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().warning("jump-pads.yml non cree : " + e.getMessage());
            }
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yml.getConfigurationSection("pads");
        if (section == null) {
            plugin.getLogger().warning("jump-pads.yml : pas de section 'pads'");
            return;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection s = section.getConfigurationSection(id);
            List<?> pos = s == null ? List.of() : s.getList("pos", List.of());
            if (pos.size() != 3) {
                plugin.getLogger().warning("jump-pads.yml : le pad " + id + " n'a pas de pos [x, y, z]");
                continue;
            }
            pads.put(id, new Pad(id, num(pos.get(0)), num(pos.get(1)), num(pos.get(2)), s.getDouble("rayon", 1.3),
                    new ArrayList<>(s.getStringList("vers"))));
        }
        plugin.getLogger().info("Jump pads du hub : " + pads.size());
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(o));
    }

    // ---------- marcher sur un pad ----------

    private Pad padAt(Location at) {
        if (at.getWorld() == null || !WORLD.equals(at.getWorld().getName())) {
            return null;
        }
        for (Pad pad : pads.values()) {
            double dy = at.getY() - pad.y();
            if (dy < -0.6 || dy > 1.2) {
                continue;
            }
            if (Math.hypot(at.getX() - (pad.x() + 0.5), at.getZ() - (pad.z() + 0.5)) <= pad.radius()) {
                return pad;
            }
        }
        return null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        Location to = e.getTo();
        if (flying.containsKey(id) || p.isFlying()) {
            return;
        }
        Pad here = padAt(to);
        if (here == null) {
            standing.remove(id);
            return;
        }
        if (here.id().equals(standing.get(id))) {
            return;                                     // deja dessus : on ne se relance pas sur place
        }
        standing.put(id, here.id());
        // LA OU LE JOUEUR REGARDE (Meox, 01/12 : "propulse-le la ou il regarde, dans les deux sens") ; s'il regarde
        // droit en bas ou en haut, le sens de sa marche
        Vector dir = to.getDirection().setY(0);
        if (dir.lengthSquared() < 0.04) {
            dir = to.toVector().subtract(e.getFrom().toVector()).setY(0);
        }
        if (dir.lengthSquared() < 1e-6) {
            return;
        }
        dir.normalize();
        Pad next = choose(here, dir);
        if (next != null) {
            launch(p, to, next);
        } else {
            boost(p, dir);                              // aucun pad devant : un saut droit devant lui
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        standing.remove(id);
        flying.remove(id);
        last.remove(id);
    }

    private static final double AUTO_RANGE = 70;     // un pad a moins de 70 blocs, meme pas dans la liste, peut etre vise
    private static final double LISTED_DOT = 0.35, AUTO_DOT = 0.85;   // ~70 degres pour la liste, ~30 pour les autres

    /** Le pad le plus dans le sens du regard : ceux de la liste du pad (large), et tous les pads proches (plus strict :
     * il faut vraiment les regarder). Ainsi chaque allee marche dans les deux sens. Sinon rien. */
    private Pad choose(Pad from, Vector dir) {
        return choose(from, dir, true);
    }

    /** auto = false : seulement les pads de la liste (l'enchainement a l'atterrissage ne part pas vers un pad vise par
     * hasard). */
    private Pad choose(Pad from, Vector dir, boolean auto) {
        Pad best = null;
        double bestDot = -1;
        for (Pad t : pads.values()) {
            if (t == from) {
                continue;
            }
            Vector d = new Vector(t.x() - from.x(), 0, t.z() - from.z());
            double dist = d.length();
            boolean listed = from.to().contains(t.id());
            if (dist < 2 || (!listed && (!auto || dist > AUTO_RANGE))) {
                continue;
            }
            double dot = d.multiply(1 / dist).dot(dir);
            if (dot >= (listed ? LISTED_DOT : AUTO_DOT) && dot > bestDot) {
                bestDot = dot;
                best = t;
            }
        }
        return best;
    }

    /** Pas de pad dans le regard : on propulse quand meme le joueur droit devant lui (un bond, pas un vol). */
    private void boost(Player p, Vector dir) {
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        Long before = last.get(id);
        if (before != null && now - before < COOLDOWN_MS) {
            return;
        }
        last.put(id, now);
        p.setVelocity(dir.clone().multiply(1.9).setY(0.85));
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_WIND_CHARGE_WIND_BURST, 0.8f, 1.1f);
        w.spawnParticle(Particle.CLOUD, p.getLocation(), 18, 0.5, 0.1, 0.5, 0.06);
    }

    // ---------- le saut ----------

    private void launch(Player p, Location from, Pad target) {
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        Long before = last.get(id);
        if (before != null && now - before < COOLDOWN_MS) {
            return;
        }
        Vector v = solve(from.toVector(), target.feet());
        if (v == null) {
            plugin.getLogger().warning("Jump pad : pas de trajectoire possible vers " + target.id());
            return;
        }
        last.put(id, now);
        p.setVelocity(v);
        Vector dir = target.feet().subtract(from.toVector()).setY(0).normalize();
        flying.put(id, new Flight(target, dir));
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_WIND_CHARGE_WIND_BURST, 1.0f, 0.9f);
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.2f);
        w.spawnParticle(Particle.CLOUD, p.getLocation(), 30, 0.6, 0.2, 0.6, 0.08);
        int[] ticks = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            ticks[0]++;
            if (!p.isOnline() || flying.get(id) == null) {
                task.cancel();
                return;
            }
            if (ticks[0] > 4 && p.isOnGround() || ticks[0] > 200) {
                task.cancel();
                land(p, flying.remove(id));
                return;
            }
            w.spawnParticle(Particle.FIREWORK, p.getLocation().add(0, 0.6, 0), 2, 0.15, 0.15, 0.15, 0.01);
            w.spawnParticle(Particle.CLOUD, p.getLocation(), 1, 0.1, 0.1, 0.1, 0.0);
        }, 1L, 1L);
    }

    /** L'atterrissage : pres de la cible, on est "sur" ce pad ; si c'est un pad de relais, il relance dans le meme sens. */
    private void land(Player p, Flight f) {
        if (f == null) {
            return;
        }
        Location at = p.getLocation();
        if (at.toVector().setY(0).distance(f.target().feet().setY(0)) > ARRIVAL) {
            return;
        }
        standing.put(p.getUniqueId(), f.target().id());
        p.getWorld().playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
        Pad next = choose(f.target(), f.dir(), false);
        if (next != null) {
            last.remove(p.getUniqueId());
            launch(p, at, next);
        }
    }

    /** La vitesse de depart pour aller de a vers b (les pieds), en suivant la physique du jeu. On essaie toutes les durees
     * de vol et on garde l'arc dont le sommet est le plus proche d'une hauteur agreable (un quart de la distance). */
    static Vector solve(Vector a, Vector b) {
        double dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ(), dy = b.getY() - a.getY();
        double d = Math.hypot(dx, dz);
        if (d < 1.0) {
            return null;
        }
        double wanted = Math.max(3.0, Math.min(14.0, 0.22 * d)) + Math.max(0.0, dy);
        Vector best = null;
        double bestScore = Double.MAX_VALUE;
        for (int t = 5; t <= 140; t++) {
            double k = (1 - Math.pow(0.91, t)) / 0.09;    // distance parcourue en t ticks pour 1 bloc/tick au depart
            double vh = d / k;
            if (vh > MAX_SPEED || heightAt(MAX_UP, t) < dy) {
                continue;
            }
            double lo = -2.0, hi = MAX_UP;
            for (int i = 0; i < 40; i++) {
                double mid = (lo + hi) / 2;
                if (heightAt(mid, t) < dy) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            double vy = (lo + hi) / 2;
            if (!descending(vy, t)) {
                continue;                               // il faut arriver en redescendant, pas en montant
            }
            double score = Math.abs(apex(vy) - wanted);
            if (score < bestScore) {
                bestScore = score;
                best = new Vector(dx / d * vh, vy, dz / d * vh);
            }
        }
        return best;
    }

    private static double heightAt(double vy, int t) {
        double y = 0;
        for (int i = 0; i < t; i++) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
        }
        return y;
    }

    private static boolean descending(double vy, int t) {
        for (int i = 0; i < t; i++) {
            vy = (vy - 0.08) * 0.98;
        }
        return vy < 0;
    }

    private static double apex(double vy) {
        double y = 0, top = 0;
        while (vy > 0) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            top = Math.max(top, y);
        }
        return top;
    }

    // Les pads poses le 01/12 (mesures dans la sauvegarde) : le balcon du temple, le chemin nord, et les 5 grandes
    // allees (debut, milieu, fin). pos = ou sont les PIEDS (le dessus du sol), en coordonnees de bloc.
    private static final String DEFAULTS = """
            # Les JUMP PADS du hub de Blockoxia.
            # Un pad : pos = ou sont les pieds [x, y, z] ; rayon (en blocs, 1.3 par defaut) ; vers = les pads ou il envoie.
            # Un pad envoie seulement dans le sens ou le joueur marche. Sans "vers", c'est juste un point d'arrivee.
            # Apres un changement : redemarrer le serveur (jamais /reload).
            pads:
              temple:
                pos: [0, 104, -175]
                rayon: 2.6
                vers: [place]
              place:
                pos: [0, 96, -134]
              place_sortie:
                pos: [0, 99, -100]
                vers: [anneau_nord]
              anneau_nord:
                pos: [0, 102, -56]
                vers: [place_sortie]
              ne_debut:
                pos: [56, 101, -21]
                vers: [ne_milieu]
              ne_milieu:
                pos: [98, 101, -36]
                vers: [ne_debut, ne_fin]
              ne_fin:
                pos: [141, 101, -52]
                vers: [ne_milieu]
              no_debut:
                pos: [-56, 101, -21]
                vers: [no_milieu]
              no_milieu:
                pos: [-98, 101, -36]
                vers: [no_debut, no_fin]
              no_fin:
                pos: [-139, 101, -51]
                vers: [no_milieu]
              se_debut:
                pos: [51, 101, 30]
                vers: [se_milieu]
              se_milieu:
                pos: [88, 102, 51]
                vers: [se_debut, se_fin]
              se_fin:
                pos: [126, 102, 73]
                vers: [se_milieu]
              so_debut:
                pos: [-55, 102, 32]
                vers: [so_milieu]
              so_milieu:
                pos: [-93, 102, 53]
                vers: [so_debut, so_fin]
              so_fin:
                pos: [-130, 101, 75]
                vers: [so_milieu]
              sud_debut:
                pos: [0, 101, 61]
                vers: [sud_milieu]
              sud_milieu:
                pos: [0, 101, 105]
                vers: [sud_debut, sud_fin]
              sud_fin:
                pos: [0, 101, 149]
                vers: [sud_milieu]
            """;
}
