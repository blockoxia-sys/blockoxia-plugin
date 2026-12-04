package fr.blockox.hub;

import fr.blockox.Site;
import fr.blockox.gems.GemsModule;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Les PNJ du spawn (Meox, 30/11 : "des PNJ qui proposent des choses") : des MANNEQUINS (entite de la 26.x, un vrai
 * modele de joueur, sans plugin en plus) poses sur la PLACE RONDE de l'ile nord, devant le temple (Meox, 01/12 : ses 4
 * ronds rouges sur la capture) : on les voit en arrivant par l'allee du centre, au lieu de les chercher dans la nef.
 * Ils suivent du regard le joueur le plus proche, puis reviennent face au CENTRE de la place (Meox, 02/12 : ils
 * tournaient le dos aux joueurs, qui arrivent du temple au nord, ou le spawn est pose).
 * Clic (droit ou gauche) : Survie, Creatif, Prison (bientot), Faction (bientot), Boutique.
 * Non sauvegardes (setPersistent false) : recrees a chaque demarrage, jamais en double ; leurs chunks restent charges. */
public final class HubNpcs implements Listener {
    private static final String WORLD = "hub";
    // (Meox, 02/12 au soir) : les PNJ sont debout sur les SOCLES EN BLOCS qu'il a construits pres de l'escalier (une laine
    // de couleur au centre, posee sur le sol de la place) : les pieds sur la laine (y 97), plus de podium 3D (il
    // ferait double emploi avec ses socles)
    private static final double FEET = 97.0;
    private static final double PODIUM_TOP = 0;
    private static final boolean PODIUMS = false;
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x6FE07A, CYAN = 0x6EF4FF,
            RED = 0xFF6B6B, VIOLET = 0xB9A6FF, ORANGE = 0xFF9A3C;
    // le centre de la place ronde (son bord d'or va de x -34 a 34 et de z -173 a -111) : les PNJ le regardent
    private static final double CENTER_X = 0.5, CENTER_Z = -141.5;
    // (Meox, 04/12 : « deux gobelins qui se fight a la place de Steve ») : ce PNJ-la est invisible, le combat le remplace
    private static final String FIGHT = "faction";

    /** skinId : le skin du pack (outils/personnages, 02/12) ; who : le nom du personnage, ecrit sous son titre. */
    private record Npc(String id, int x, int z, String title, int color, String hint, Material hand, UUID skin,
                       String skinId, String who) {
    }

    private static final List<Npc> NPCS = List.of(
            new Npc("survie", -21, -127, "SURVIE", GREEN, "Clic : partir en Survie", Material.DIAMOND_PICKAXE,
                    UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000a1"), "jardiniere", "Mila la Jardinière"),
            new Npc("creatif", -12, -121, "CRÉATIF", CYAN, "Clic : ta parcelle", Material.GRASS_BLOCK,
                    UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000b6"), "architecte", "Iris l'Architecte"),
            new Npc("prison", 12, -121, "PRISON", RED, "Bientôt !", Material.IRON_PICKAXE,
                    UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000c3"), "mineur", "Gaston le Mineur"),
            new Npc("faction", 21, -127, "FACTION", ORANGE, "Bientôt !", Material.IRON_SWORD,
                    UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000e4"), "chevalier", "Sire Arthus"));
    // (Meox, 02/12 au soir) : Rubis la Marchande (BOUTIQUE) est mise de cote : un vrai marche se prepare. Pour la remettre :
    // new Npc("boutique", x, z, "BOUTIQUE", GOLD, "Clic : gemmes et grades", Material.EMERALD,
    //         UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000d8"), "marchande", "Rubis la Marchande")

    private final JavaPlugin plugin;
    private final GemsModule gems;
    private final NamespacedKey key;
    private final List<Mannequin> spawned = new ArrayList<>();
    private final Map<UUID, Float> restYaw = new HashMap<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();

    public HubNpcs(JavaPlugin plugin, GemsModule gems) {
        this.plugin = plugin;
        this.gems = gems;
        this.key = new NamespacedKey(plugin, "npc");
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskLater(plugin, this::spawnAll, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::lookAtPlayers, 60L, 4L);
    }

    /** Le yaw qui fait regarder le centre de la place depuis (x, z) (le yaw de Minecraft : 0 = sud, 90 = ouest). */
    private static float yawToCenter(Npc n) {
        double dx = CENTER_X - (n.x() + 0.5), dz = CENTER_Z - (n.z() + 0.5);
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static Component text(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    private void spawnAll() {
        World w = Bukkit.getWorld(WORLD);
        if (w == null) {
            plugin.getLogger().warning("PNJ du hub : monde " + WORLD + " introuvable");
            return;
        }
        for (Npc n : NPCS) {
            w.addPluginChunkTicket(n.x() >> 4, n.z() >> 4, plugin);
            for (Entity old : w.getChunkAt(n.x() >> 4, n.z() >> 4).getEntities()) {
                if (old.getPersistentDataContainer().has(key, PersistentDataType.STRING)) {
                    old.remove();
                }
            }
        }
        for (Npc n : NPCS) {
            // le PODIUM du PNJ (Meox, 01/12 : "des podiums adaptes pour mettre les PNJ dedans") : un modele du pack
            // (podium_<id>, a la couleur du mode), pose sous ses pieds ; meme cle que les PNJ : retire au redemarrage
            float yaw = yawToCenter(n);
            if (PODIUMS) {
            org.bukkit.inventory.ItemStack model = new ItemStack(Material.PAPER);
            org.bukkit.inventory.meta.ItemMeta meta = model.getItemMeta();
            meta.setItemModel(new NamespacedKey("blockoxia", "podium_" + n.id()));
            model.setItemMeta(meta);
            // la banniere du podium (au nord du modele) va DERRIERE le PNJ : un PNJ tourne vers le sud (yaw 0) veut
            // un podium a yaw 180 (le jeu fait faire un demi-tour aux item displays, voir DecoTool.toWorld)
            w.spawn(new Location(w, n.x() + 0.5, FEET + 0.5, n.z() + 0.5, yaw + 180f, 0f), org.bukkit.entity.ItemDisplay.class, d -> {
                d.setItemStack(model);
                d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
                d.setPersistent(false);
                d.setViewRange(2.0f);
                d.getPersistentDataContainer().set(key, PersistentDataType.STRING, "podium");
            });
            }
            // tournes vers le centre de la place ; les pieds sur le dessus du podium (3/16 de bloc), sans gravite
            // (le podium est un modele : on ne tient pas dessus)
            Location at = new Location(w, n.x() + 0.5, FEET + PODIUM_TOP, n.z() + 0.5, yaw, 0f);
            Mannequin made = w.spawn(at, Mannequin.class, m -> {
                m.setPersistent(false);
                m.setGravity(false);
                m.setInvulnerable(true);
                m.setSilent(true);
                m.setImmovable(true);
                m.setRemoveWhenFarAway(false);
                m.setProfile(PnjTenue.profile(n.skin(), n.skinId()));
                // aucun texte flottant au-dessus (Meox, 03/12) : la banniere du podium dit deja le mode ; null cache
                // aussi le « NPC » que le jeu ecrit sous un mannequin
                m.setDescription(null);
                if (FIGHT.equals(n.id())) {
                    // la Faction : deux gobelins qui se battent (le decor gobelins_combat, pose par /deco plan
                    // gobelins) prennent la place de Sire Arthus ; lui reste la, INVISIBLE et grossi, pour qu'un clic
                    // sur le combat dise toujours ce qu'est la Faction
                    m.setInvisible(true);
                    var scale = m.getAttribute(org.bukkit.attribute.Attribute.SCALE);
                    if (scale != null) {
                        scale.setBaseValue(2.0);
                    }
                } else {
                    m.getEquipment().setItemInMainHand(new ItemStack(n.hand()));
                }
                m.getPersistentDataContainer().set(key, PersistentDataType.STRING, n.id());
            });
            made.setBodyYaw(yaw);                       // le corps aussi (un mannequin ne le tourne pas tout seul)
            spawned.add(made);
            restYaw.put(made.getUniqueId(), yaw);
        }
        plugin.getLogger().info("PNJ du hub : " + spawned.size() + " poses");
    }

    /** Chaque PNJ tourne la tete vers le joueur le plus proche (a moins de 10 blocs) : ils ont l'air vivants. Sans
     * personne autour, il revient face au centre (avant, il restait tourne vers le dernier joueur passe). */
    private void lookAtPlayers() {
        for (Mannequin m : spawned) {
            if (!m.isValid()) {
                continue;
            }
            Player near = null;
            double best = 100;
            for (Player p : m.getWorld().getPlayers()) {
                double d = p.getLocation().distanceSquared(m.getLocation());
                if (d < best) {
                    best = d;
                    near = p;
                }
            }
            if (near != null) {
                Location e = near.getEyeLocation();
                Location me = m.getEyeLocation();
                double dx = e.getX() - me.getX(), dy = e.getY() - me.getY(), dz = e.getZ() - me.getZ();
                float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
                m.setRotation(yaw, pitch);
                m.setBodyYaw(yaw);
            } else {
                Float rest = restYaw.get(m.getUniqueId());
                if (rest != null && (Math.abs(m.getLocation().getYaw() - rest) > 0.5f || Math.abs(m.getBodyYaw() - rest) > 0.5f)) {
                    m.setRotation(rest, 0f);
                    m.setBodyYaw(rest);
                }
            }
        }
    }

    private String idOf(Entity e) {
        return e.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    @EventHandler
    public void onInteract(PlayerInteractEntityEvent e) {
        String id = idOf(e.getRightClicked());
        if (id == null) {
            return;
        }
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND) {
            use(e.getPlayer(), id);
        }
    }

    @EventHandler
    public void onHit(EntityDamageByEntityEvent e) {
        String id = idOf(e.getEntity());
        if (id == null) {
            return;
        }
        e.setCancelled(true);
        if (e.getDamager() instanceof Player p) {
            use(p, id);
        }
    }

    private void use(Player p, String id) {
        long now = System.currentTimeMillis();
        Long before = lastClick.put(p.getUniqueId(), now);
        if (before != null && now - before < 600) {
            return;
        }
        switch (id) {
            case "survie", "creatif" -> {
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.2f);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mvtp " + p.getName() + " " + id);
            }
            case "faction" -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.8f);
                p.sendMessage(text("La Faction arrive plus tard ! ", ORANGE).append(text("Suis les nouveautés sur ", GRAY))
                        .append(text(Site.NAME, GOLD).clickEvent(ClickEvent.openUrl(Site.URL))));
            }
            case "prison" -> {
                // (02/12 : la Prison est installee) : le PNJ lance /prison, qui fait entrer les testeurs et les devs, et
                // repond "bientot" aux autres tant qu'elle est fermee (prison.yml, ouverte: false)
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.8f);
                p.performCommand("prison");
            }
            default -> {
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
                p.sendMessage(text("Tes Gemmes : ", WHITE).append(gems.amount(p.getUniqueId())));
                p.sendMessage(text("▸ Ouvrir la boutique : ", GRAY).append(text(Site.NAME + "/boutique", GOLD)
                        .decorate(TextDecoration.UNDERLINED).clickEvent(ClickEvent.openUrl(Site.URL + "boutique"))));
            }
        }
    }
}
