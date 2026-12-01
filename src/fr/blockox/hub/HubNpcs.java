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
 * Ils suivent du regard le joueur le plus proche. Clic (droit ou gauche) : Survie, Creatif, Prison (bientot), Boutique.
 * Non sauvegardes (setPersistent false) : recrees a chaque demarrage, jamais en double ; leurs chunks restent charges. */
public final class HubNpcs implements Listener {
    private static final String WORLD = "hub";
    private static final double FEET = 96.0; // le sol de la place est a y 95 (lu dans la sauvegarde du 01/12)
    private static final double PODIUM_TOP = 3.0 / 16; // le dessus du podium (Blockoxia_Pack/modeles_deco/podiums.py)
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x6FE07A, CYAN = 0x6EF4FF,
            RED = 0xFF6B6B, VIOLET = 0xB9A6FF;

    private record Npc(String id, int x, int z, String title, int color, String hint, Material hand, UUID skin) {
    }

    private static final List<Npc> NPCS = List.of(
            new Npc("survie", -17, -129, "SURVIE", GREEN, "Clic : partir en Survie", Material.DIAMOND_PICKAXE,
                    UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000a1")),
            new Npc("creatif", -12, -124, "CRÉATIF", CYAN, "Clic : ta parcelle", Material.GRASS_BLOCK,
                    UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000b6")),
            new Npc("prison", 4, -122, "PRISON", RED, "Bientôt !", Material.IRON_BARS,
                    UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000c3")),
            new Npc("boutique", 14, -125, "BOUTIQUE", GOLD, "Clic : gemmes et grades", Material.EMERALD,
                    UUID.fromString("5e0b5f7c-1c3a-4c5e-9a10-0000000000d8")));

    private final JavaPlugin plugin;
    private final GemsModule gems;
    private final NamespacedKey key;
    private final List<Mannequin> spawned = new ArrayList<>();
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
            org.bukkit.inventory.ItemStack model = new ItemStack(Material.PAPER);
            org.bukkit.inventory.meta.ItemMeta meta = model.getItemMeta();
            meta.setItemModel(new NamespacedKey("blockoxia", "podium_" + n.id()));
            model.setItemMeta(meta);
            // yaw 180 : le devant du modele (sa banniere, au nord du modele) regarde vers le nord, derriere le PNJ
            // (le jeu fait faire un demi-tour aux item displays, voir DecoTool.toWorld)
            w.spawn(new Location(w, n.x() + 0.5, FEET + 0.5, n.z() + 0.5, 180f, 0f), org.bukkit.entity.ItemDisplay.class, d -> {
                d.setItemStack(model);
                d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
                d.setPersistent(false);
                d.setViewRange(2.0f);
                d.getPersistentDataContainer().set(key, PersistentDataType.STRING, "podium");
            });
            // tournes vers le sud (yaw 0) : face aux joueurs qui arrivent par l'allee du centre ; les pieds sur le
            // dessus du podium (3/16 de bloc), sans gravite (le podium est un modele : on ne tient pas dessus)
            Location at = new Location(w, n.x() + 0.5, FEET + PODIUM_TOP, n.z() + 0.5, 0f, 0f);
            spawned.add(w.spawn(at, Mannequin.class, m -> {
                m.setPersistent(false);
                m.setGravity(false);
                m.setInvulnerable(true);
                m.setSilent(true);
                m.setImmovable(true);
                m.setRemoveWhenFarAway(false);
                m.setProfile(ResolvableProfile.resolvableProfile().uuid(n.skin()).build());
                m.customName(text(n.title(), n.color()).decorate(TextDecoration.BOLD));
                m.setCustomNameVisible(true);
                m.setDescription(text("▸ " + n.hint(), GRAY));
                m.getEquipment().setItemInMainHand(new ItemStack(n.hand()));
                m.getPersistentDataContainer().set(key, PersistentDataType.STRING, n.id());
            }));
        }
        plugin.getLogger().info("PNJ du hub : " + spawned.size() + " poses");
    }

    /** Chaque PNJ tourne la tete vers le joueur le plus proche (a moins de 10 blocs) : ils ont l'air vivants. */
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
            case "prison" -> {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.8f);
                p.sendMessage(text("La Prison arrive bientôt ! ", RED).append(text("Suis les nouveautés sur ", GRAY))
                        .append(text(Site.NAME, GOLD).clickEvent(ClickEvent.openUrl(Site.URL))));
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
