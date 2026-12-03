package fr.blockox.guide;

import fr.blockox.hub.PoliceJeu;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** LEON, LE VRAI GUIDE (Meox, 03/12 : "le guide, ce n'est pas un guide, ce sont des quetes du jour ; fais un VRAI guide
 * qui t'explique ce qu'est le jeu, quoi faire, avec une bulle comme Paladium").
 * Un clic sur Leon (le mannequin du hub, pose par QuetesModule) : il PARLE. Au-dessus de sa tete, une bulle de bande
 * dessinee (l'image vient du pack : Blockoxia_Pack/guide_pack.py) que seul ce joueur voit ; le texte s'y ecrit lettre a
 * lettre, avec une petite voix (des notes courtes). Une replique apres l'autre (guide.yml) : un clic passe a la suivante
 * (ou finit d'ecrire celle en cours) ; sinon elle avance toute seule apres le temps de la lire. Les quetes du jour,
 * elles, restent sur /quetes (Leon le dit). LES CODES ET LES MESURES SONT AUSSI DANS LE PACK. */
public final class GuideModule implements Listener {
    private static final Key FONT = Key.key("blockoxia", "guide");
    private static final char BUBBLE = '';
    /** La bulle : 200 de large, le texte 180 (10 de marge) ; 3 lignes au plus par replique. */
    private static final int BUBBLE_W = 200, TEXT_W = 180, MARGIN = 10, MAX_LINES = 3;
    private static final TextColor INK = TextColor.color(0x3B2A1A);
    private static final double HEIGHT = 2.75, MAX_DISTANCE = 12;
    private final JavaPlugin plugin;
    private final NamespacedKey guideKey;
    private final File file;
    private final List<String> lines = new ArrayList<>();
    private final Map<UUID, Talk> talks = new HashMap<>();

    /** Une conversation en cours : la replique, ce qui est deja ecrit, la bulle, le temps avant la suite. */
    private static final class Talk {
        int index;
        List<String> text;
        int typed;
        int total;
        int wait;
        TextDisplay bubble;
        Entity npc;
        BukkitTask task;
    }

    public GuideModule(JavaPlugin plugin) {
        this.plugin = plugin;
        this.guideKey = new NamespacedKey(plugin, "guide");          // la marque de Leon (QuetesModule)
        this.file = new File(plugin.getDataFolder(), "guide.yml");
    }

    public void enable() {
        load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void disable() {
        for (UUID id : new ArrayList<>(talks.keySet())) {
            end(id);
        }
    }

    private void load() {
        if (!file.exists()) {
            try {
                file.getParentFile().mkdirs();
                Files.writeString(file.toPath(), DEFAULT_YML, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().warning("guide.yml : " + e.getMessage());
            }
        }
        lines.clear();
        lines.addAll(YamlConfiguration.loadConfiguration(file).getStringList("repliques"));
    }

    private boolean isGuide(Entity e) {
        return e.getPersistentDataContainer().has(guideKey, PersistentDataType.BYTE);
    }

    // ---------- les clics sur Leon ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(PlayerInteractEntityEvent e) {
        if (isGuide(e.getRightClicked())) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND) {
                talk(e.getPlayer(), e.getRightClicked());
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onHit(EntityDamageByEntityEvent e) {
        if (isGuide(e.getEntity()) && e.getDamager() instanceof Player p) {
            e.setCancelled(true);
            talk(p, e.getEntity());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        end(e.getPlayer().getUniqueId());
    }

    /** Parler a Leon : commence, finit d'ecrire la replique en cours, ou passe a la suivante. */
    public void talk(Player p, Entity npc) {
        if (lines.isEmpty()) {
            return;
        }
        Talk t = talks.get(p.getUniqueId());
        if (t == null) {
            t = new Talk();
            t.npc = npc;
            talks.put(p.getUniqueId(), t);
            show(p, t, 0);
            final Talk talk = t;
            t.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(p, talk), 1L, 1L);
            return;
        }
        if (t.typed < t.total) {
            t.typed = t.total;              // un clic pendant qu'il ecrit : la replique s'affiche en entier
            render(t);
        } else {
            next(p, t);
        }
    }

    private void show(Player p, Talk t, int index) {
        t.index = index;
        t.text = PoliceJeu.wrap(lines.get(index), TEXT_W);
        if (t.text.size() > MAX_LINES) {
            t.text = new ArrayList<>(t.text.subList(0, MAX_LINES));
        }
        t.total = 0;
        for (String l : t.text) {
            t.total += l.length();
        }
        t.typed = 0;
        t.wait = 0;
        if (t.bubble == null || !t.bubble.isValid()) {
            Location at = t.npc.getLocation().add(0, HEIGHT, 0);
            t.bubble = at.getWorld().spawn(at, TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setVisibleByDefault(false);
                d.setBillboard(Display.Billboard.CENTER);
                d.setDefaultBackground(false);
                d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                d.setShadowed(false);
                // (03/12, vu en jeu) la bulle et le texte sont des lettres du MEME plan : avec la profondeur, le jeu ne
                // savait pas laquelle dessiner devant et des lettres disparaissaient (z-fighting). En "see-through", il
                // dessine dans l'ordre, sans profondeur : la bulle d'abord, le texte par-dessus.
                d.setSeeThrough(true);
                d.setLineWidth(400);
                d.setAlignment(TextDisplay.TextAlignment.LEFT);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                        new Vector3f(0.6f, 0.6f, 0.6f), new AxisAngle4f()));
            });
            p.showEntity(plugin, t.bubble);
        }
        render(t);
    }

    private void next(Player p, Talk t) {
        if (t.index + 1 >= lines.size()) {
            end(p.getUniqueId());
            p.sendActionBar(Component.text("Clique sur Léon pour réécouter.", NamedTextColor.GRAY));
            return;
        }
        show(p, t, t.index + 1);
    }

    private void tick(Player p, Talk t) {
        if (!p.isOnline() || t.npc == null || !t.npc.isValid() || !p.getWorld().equals(t.npc.getWorld())
                || p.getLocation().distanceSquared(t.npc.getLocation()) > MAX_DISTANCE * MAX_DISTANCE) {
            end(p.getUniqueId());
            return;
        }
        if (t.bubble != null && t.bubble.isValid()) {
            Location want = t.npc.getLocation().add(0, HEIGHT, 0);
            if (want.distanceSquared(t.bubble.getLocation()) > 0.01) {
                t.bubble.teleport(want);
            }
        }
        if (t.typed < t.total) {
            int before = t.typed;
            t.typed = Math.min(t.total, t.typed + 2);
            render(t);
            // la petite voix de Leon : une note courte toutes les 3 lettres
            if (before / 3 != t.typed / 3) {
                p.playSound(t.npc.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.25f,
                        1.3f + ThreadLocalRandom.current().nextFloat() * 0.4f);
            }
            return;
        }
        // le temps de lire, puis la suite (plus la replique est longue, plus il attend)
        if (++t.wait > 40 + t.total) {
            next(p, t);
        }
    }

    /** La bulle et le texte deja ecrit. La 1re ligne commence par la bulle (placee 10 a gauche du texte, puis on revient
     * au debut de la ligne) ; chaque ligne est completee a 180 pour que la bulle ne bouge pas pendant l'ecriture. */
    private void render(Talk t) {
        if (t.bubble == null || !t.bubble.isValid()) {
            return;
        }
        TextComponent.Builder out = Component.text();
        int left = t.typed;
        for (int i = 0; i < t.text.size(); i++) {
            String full = t.text.get(i);
            String shown = full.substring(0, Math.max(0, Math.min(full.length(), left)));
            left -= full.length();
            if (i > 0) {
                out.append(Component.newline());
            } else {
                out.append(glyphs(PoliceJeu.space(-MARGIN) + (char) (BUBBLE + t.text.size() - 1)
                        + PoliceJeu.space(MARGIN - (BUBBLE_W + 1))));
            }
            out.append(Component.text(shown, INK).shadowColor(ShadowColor.none()));
            out.append(glyphs(PoliceJeu.space(TEXT_W - PoliceJeu.width(shown))));
        }
        t.bubble.text(out.build());
    }

    private static Component glyphs(String s) {
        return Component.text(s).font(FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none());
    }

    private void end(UUID id) {
        Talk t = talks.remove(id);
        if (t == null) {
            return;
        }
        if (t.task != null) {
            t.task.cancel();
        }
        if (t.bubble != null) {
            t.bubble.remove();
        }
    }

    private static final String DEFAULT_YML = """
            # LEON, LE GUIDE DU HUB : ce qu'il dit, une replique apres l'autre, dans sa bulle (3 lignes au plus : environ
            # 90 lettres). Un clic sur Leon passe a la suivante. Apres un changement : redemarrer le serveur.
            repliques:
              - "Salut ! Moi, c'est Léon, le guide de Blockoxia. Je vais tout t'expliquer !"
              - "Ici, c'est le hub : le point de départ. D'ici, tu pars dans tous les modes."
              - "Pour jouer, va voir les personnages sous les grands panneaux. Ou utilise ta boussole !"
              - "La SURVIE : construis ta base, explore et survis avec tes amis."
              - "Le CRÉATIF : une parcelle rien qu'à toi, pour construire tout ce que tu veux."
              - "La PRISON arrive bientôt : mine, gagne de l'argent et monte de rang !"
              - "Les émeraudes rouges, ce sont les gemmes : elles servent pour les cosmétiques."
              - "Chaque jour : /recompense pour ton cadeau, et /quetes pour tes quêtes du jour."
              - "Perdu ? Tape /hub pour revenir ici. Amuse-toi bien sur Blockoxia !"
            """;
}
