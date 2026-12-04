package fr.blockox.staff;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** LES DECORS ANIMES PAR IMAGES CLES (les gobelins, Meox 04/12 : « qu'ils marchent, d'autres qui tapent mieux avec la
 * pioche » ; « un IDLE quand ils ne bougent pas »).
 * Un decor « clip » est coupe en morceaux (un item_display par os : jambes, haut du corps, bras, tete). Les poses sont
 * calculees a l'avance (Blockoxia_Pack/modeles_deco/gobelin_anime.py) et rangees dans gobelins_anim.json : pour chaque
 * os, quelques IMAGES CLES (le tick du cycle, la rotation, le deplacement). Quand un morceau arrive sur une cle, on lui
 * envoie la suivante et le temps pour y aller : le jeu du joueur glisse tout seul de l'une a l'autre. Rien a calculer,
 * et une frappe peut durer 4 ticks (l'ancienne balance, recalculee toutes les 10 ticks, ne pouvait pas).
 * Le marcheur (« marche » dans decors.yml) avance tout droit, s'arrete (il respire, regarde autour), fait demi-tour,
 * revient : tout se deduit de l'heure du serveur, rien a sauver. Un decor sans joueur a 48 blocs ne recoit rien. */
final class DecoAnimation {
    /** Le marcheur : longueur du trajet (blocs), vitesse (blocs / s), pause a chaque bout (s), les clips. */
    record Walk(double length, double speed, double pause, String moveClip, String idleClip) {
    }

    private record Key(int t, Quaternionf q, Vector3f c) {
    }

    /** Un choc : son tick, son point (unites du modele), sa sorte (null : une pioche dans la pierre ; "bouclier" : une
     * epee qui frappe un bouclier, les gobelins de la Faction). */
    private record Hit(int t, double x, double y, double z, String kind) {
    }

    /** next[t] : la cle a viser quand le cycle passe au tick t (-1 : rien a envoyer) ; hits : les chocs. */
    private record Clip(int duration, Map<String, Key[]> bones, Map<String, int[]> next, List<Hit> hits) {
    }

    private static final int TURN = 20;              // un demi-tour : 1 seconde
    private static final int MOVE_STEP = 4;          // le marcheur : une nouvelle position tous les 4 ticks (le jeu lisse)

    private final JavaPlugin plugin;
    private final NamespacedKey originKey = new NamespacedKey("blockoxia", "deco_origine");
    private final Map<String, Clip> clips = new HashMap<>();
    private final Map<String, Group> groups = new HashMap<>();

    private static final class Part {
        final ItemDisplay entity;
        final String bone;
        boolean synced;

        Part(ItemDisplay entity, String bone) {
            this.entity = entity;
            this.bone = bone;
        }
    }

    private static final class Group {
        final Map<UUID, Part> parts = new HashMap<>();
        String clip;
        Walk walk;
        float scale;
        int seed;
        boolean watched;
        int nextWatchCheck;
        String playing;                      // le clip joue au dernier tick (un changement : tout resynchroniser)
        Location origin;
    }

    DecoAnimation(JavaPlugin plugin) {
        this.plugin = plugin;
        load();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 41L, 1L);
    }

    boolean has(String clip) {
        return clip != null && clips.containsKey(clip);
    }

    // ---------- les cles, lues dans le plugin (gobelins_anim.json, ecrit par gobelin_anime.py) ----------

    private void load() {
        try (InputStream in = DecoAnimation.class.getResourceAsStream("gobelins_anim.json")) {
            if (in == null) {
                plugin.getLogger().warning("gobelins_anim.json absent du plugin : gobelins sans animation");
                return;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("clips").entrySet()) {
                JsonObject c = e.getValue().getAsJsonObject();
                int duration = c.get("duree").getAsInt();
                Map<String, Key[]> bones = new HashMap<>();
                Map<String, int[]> next = new HashMap<>();
                for (Map.Entry<String, JsonElement> p : c.getAsJsonObject("parties").entrySet()) {
                    JsonArray arr = p.getValue().getAsJsonArray();
                    Key[] keys = new Key[arr.size()];
                    for (int i = 0; i < keys.length; i++) {
                        JsonArray k = arr.get(i).getAsJsonArray();
                        keys[i] = new Key(k.get(0).getAsInt(), new Quaternionf(k.get(1).getAsFloat(), k.get(2).getAsFloat(),
                                k.get(3).getAsFloat(), k.get(4).getAsFloat()),
                                new Vector3f(k.get(5).getAsFloat(), k.get(6).getAsFloat(), k.get(7).getAsFloat()));
                    }
                    int[] nx = new int[duration];
                    java.util.Arrays.fill(nx, -1);
                    for (int i = 0; i < keys.length; i++) {
                        nx[keys[i].t()] = (i + 1) % keys.length;
                    }
                    bones.put(p.getKey(), keys);
                    next.put(p.getKey(), nx);
                }
                List<Hit> hits = new ArrayList<>();
                if (c.has("chocs")) {
                    for (JsonElement h : c.getAsJsonArray("chocs")) {
                        JsonArray a = h.getAsJsonArray();
                        hits.add(new Hit(a.get(0).getAsInt(), a.get(1).getAsDouble(), a.get(2).getAsDouble(),
                                a.get(3).getAsDouble(), a.size() > 4 ? a.get(4).getAsString() : null));
                    }
                }
                clips.put(e.getKey(), new Clip(duration, bones, next, hits));
            }
            plugin.getLogger().info("Decors animes : " + clips.keySet());
        } catch (Exception ex) {
            plugin.getLogger().warning("gobelins_anim.json illisible : " + ex.getMessage());
        }
    }

    // ---------- les morceaux suivis (DecoTool nous les signale toutes les 10 ticks) ----------

    /** Un morceau d'un decor anime (son groupe = le decor entier : ses morceaux bougent ensemble). */
    void track(ItemDisplay d, String group, String bone, double scale, String clip, Walk walk) {
        Group g = groups.computeIfAbsent(group, k -> new Group());
        g.parts.computeIfAbsent(d.getUniqueId(), k -> new Part(d, bone));
        g.clip = clip;
        g.walk = walk;
        g.scale = (float) scale;
        g.seed = group.hashCode() & 0x3FFF;
        if (walk != null && g.origin == null) {
            g.origin = origin(d);
        }
    }

    /** Le point de depart du marcheur, garde dans l'entite (sinon : la ou elle est, la premiere fois). */
    private Location origin(ItemDisplay d) {
        String s = d.getPersistentDataContainer().get(originKey, PersistentDataType.STRING);
        if (s != null) {
            String[] v = s.split(";");
            if (v.length == 4) {
                try {
                    return new Location(d.getWorld(), Double.parseDouble(v[0]), Double.parseDouble(v[1]),
                            Double.parseDouble(v[2]), Float.parseFloat(v[3]), 0);
                } catch (NumberFormatException ignored) {
                    // on retombe sur la position actuelle
                }
            }
        }
        Location l = d.getLocation();
        mark(d, l);
        return l;
    }

    void mark(ItemDisplay d, Location l) {
        d.getPersistentDataContainer().set(originKey, PersistentDataType.STRING,
                l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw());
    }

    // ---------- chaque tick ----------

    private void tick() {
        int now = Bukkit.getCurrentTick();
        Iterator<Map.Entry<String, Group>> it = groups.entrySet().iterator();
        while (it.hasNext()) {
            Group g = it.next().getValue();
            g.parts.values().removeIf(p -> !p.entity.isValid());
            if (g.parts.isEmpty()) {
                it.remove();
                continue;
            }
            ItemDisplay first = g.parts.values().iterator().next().entity;
            if (now >= g.nextWatchCheck) {
                g.nextWatchCheck = now + 20;
                boolean was = g.watched;
                g.watched = !first.getLocation().getNearbyPlayers(48).isEmpty();
                if (g.watched && !was) {
                    g.parts.values().forEach(p -> p.synced = false);
                    g.playing = null;
                }
            }
            if (!g.watched) {
                continue;
            }
            int u = now + g.seed;
            String clipName = g.clip;
            int tau;
            if (g.walk != null && g.origin != null) {
                Step st = walkStep(g.walk, u);
                clipName = st.clip;
                tau = st.tau;
                if (u % MOVE_STEP == 0 || g.playing == null) {
                    Step to = walkStep(g.walk, u + MOVE_STEP);
                    Location at = along(g, to);
                    for (Part p : g.parts.values()) {
                        p.entity.setTeleportDuration(g.playing == null ? 0 : MOVE_STEP);
                        p.entity.teleport(at);
                    }
                }
            } else {
                Clip c0 = clips.get(clipName);
                tau = c0 == null ? 0 : Math.floorMod(u, c0.duration());
            }
            Clip clip = clips.get(clipName);
            if (clip == null) {
                continue;
            }
            boolean changed = !clipName.equals(g.playing);
            g.playing = clipName;
            for (Part p : g.parts.values()) {
                Key[] keys = clip.bones().get(p.bone);
                if (keys == null) {
                    // un os qui ne bouge pas dans ce clip (les jambes au repos) : sa pose de repos, une fois
                    if (changed || !p.synced) {
                        send(p.entity, null, 4, g.scale);
                        p.synced = true;
                    }
                    continue;
                }
                if (changed || !p.synced) {
                    // on prend le cycle en route : la cle qui vient, et le temps qu'il reste pour l'atteindre
                    int k = 0;
                    while (k < keys.length && keys[k].t() <= tau) {
                        k++;
                    }
                    Key target = keys[k % keys.length];
                    int dt = k < keys.length ? target.t() - tau : clip.duration() - tau + target.t();
                    send(p.entity, target, Math.max(changed ? 3 : 1, dt), g.scale);
                    p.synced = true;
                    continue;
                }
                int n = clip.next().get(p.bone)[tau];
                if (n >= 0) {
                    Key target = keys[n];
                    Key from = keys[(n - 1 + keys.length) % keys.length];
                    int dt = Math.floorMod(target.t() - from.t() - 1, clip.duration()) + 1;
                    send(p.entity, target, dt, g.scale);
                }
            }
            for (Hit h : clip.hits()) {
                if (h.t() == tau) {
                    hit(first, h, g.scale);
                }
            }
        }
    }

    private static void send(ItemDisplay d, Key k, int duration, float s) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(duration);
        Quaternionf q = k == null ? new Quaternionf() : new Quaternionf(k.q());
        Vector3f c = k == null ? new Vector3f() : new Vector3f(k.c()).mul(s);
        d.setTransformation(new Transformation(c, q, new Vector3f(s, s, s), new Quaternionf()));
    }

    private static final BlockData STONE = org.bukkit.Material.STONE.createBlockData();
    private static final BlockData RUBY = org.bukkit.Material.REDSTONE_BLOCK.createBlockData();

    /** Le coup de pioche touche : des eclats et un bruit. Sous la pointe, de l'air = le rocher a rubis du modele
     * (gob_rocher, pas un vrai bloc) : des eclats de pierre ET de rubis, le choc de la pierre et le tintement d'un
     * cristal. Sinon (le gobelin pose contre un vrai bloc) : les eclats de ce bloc. */
    private void hit(ItemDisplay d, Hit h, float scale) {
        Location c = d.getLocation();
        double rad = Math.toRadians(c.getYaw());
        double x = (8 - h.x()) / 16 * scale, y = (h.y() - 8) / 16 * scale, z = (8 - h.z()) / 16 * scale;
        Location at = new Location(c.getWorld(), c.getX() + x * Math.cos(rad) - z * Math.sin(rad), c.getY() + y,
                c.getZ() + x * Math.sin(rad) + z * Math.cos(rad));
        World w = at.getWorld();
        if ("bouclier".equals(h.kind())) {
            // l'epee frappe le bouclier : le bruit d'un bouclier qui pare, et des etincelles (Meox, 04/12 : « qu'on
            // comprenne que c'est du fight faction »)
            w.spawnParticle(Particle.CRIT, at, 10, 0.08, 0.12, 0.08, 0.25);
            w.playSound(at, org.bukkit.Sound.ITEM_SHIELD_BLOCK, org.bukkit.SoundCategory.NEUTRAL, 0.6f,
                    0.9f + (float) Math.random() * 0.2f);
            return;
        }
        Block b = w.getBlockAt(at.getBlockX(), (int) Math.floor(at.getY() - 0.05), at.getBlockZ());
        boolean rock = b.getType().isAir() || b.getType() == org.bukkit.Material.BARRIER;
        BlockData data = rock ? STONE : b.getBlockData();
        Location p = at.clone().add(0, 0.05, 0);
        w.spawnParticle(Particle.BLOCK, p, 8, 0.12, 0.05, 0.12, 0.08, data);
        float pitch = 0.75f + (float) Math.random() * 0.2f;
        w.playSound(at, data.getSoundGroup().getHitSound(), org.bukkit.SoundCategory.BLOCKS, 0.55f, pitch);
        if (rock) {
            w.spawnParticle(Particle.BLOCK, p, 5, 0.1, 0.06, 0.1, 0.1, RUBY);
            w.playSound(at, org.bukkit.Sound.BLOCK_AMETHYST_BLOCK_HIT, org.bukkit.SoundCategory.BLOCKS, 0.5f, pitch + 0.4f);
        }
    }

    // ---------- le marcheur ----------

    private record Step(String clip, int tau, double dist, float yawOffset) {
    }

    /** Ou en est le marcheur au tick u : aller (marche), pause (repos), demi-tour (marche sur place), retour... */
    private Step walkStep(Walk w, int u) {
        int go = Math.max(1, (int) Math.round(w.length() / w.speed() * 20));
        int pause = (int) Math.round(w.pause() * 20);
        int half = go + pause + TURN;
        int t = Math.floorMod(u, 2 * half);
        boolean back = t >= half;
        int s = t - (back ? half : 0);
        Clip move = clips.get(w.moveClip());
        Clip idle = clips.get(w.idleClip());
        int moveTau = move == null ? 0 : Math.floorMod(u, move.duration());
        if (s < go) {
            double d = w.length() * s / go;
            return new Step(w.moveClip(), moveTau, back ? w.length() - d : d, back ? 180f : 0f);
        }
        if (s < go + pause) {
            int idleTau = idle == null ? 0 : (s - go) % idle.duration();
            return new Step(w.idleClip(), idleTau, back ? 0 : w.length(), back ? 180f : 0f);
        }
        float turn = 180f * (s - go - pause) / TURN;
        return new Step(w.moveClip(), moveTau, back ? 0 : w.length(), (back ? 180f : 0f) + turn);
    }

    private static Location along(Group g, Step st) {
        Location o = g.origin;
        double rad = Math.toRadians(o.getYaw());
        double dx = -Math.sin(rad) * st.dist(), dz = Math.cos(rad) * st.dist();
        return new Location(o.getWorld(), o.getX() + dx, o.getY(), o.getZ() + dz, o.getYaw() + st.yawOffset(), 0);
    }
}
