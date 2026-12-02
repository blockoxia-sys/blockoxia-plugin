package fr.blockox.prison;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** ETAPE 7 : LE DIDACTICIEL DU DIRECTEUR CORINDON (decisions Q2, Q11, Q12).
 * - A la 1re arrivee dans la Prison : le Directeur Corindon raconte l'histoire (textes dans prison.yml), puis 3 objectifs :
 *   miner 64 blocs, vendre (/vendre), passer au rang B (/rankup). Une petite recompense en tokens a la fin.
 * - L'objectif en cours s'affiche en bas de l'ecran. Le PNJ « Directeur Corindon » (au spawn, pose avec
 *   /prisonadmin corindon) le redit quand on clique dessus. Le PNJ est le Mannequin de Paper, comme le Guide de Meox. */
final class PrisonDidacticiel implements Listener {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xE0464E;

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final File file;
    private final NamespacedKey cle;
    private final Set<UUID> enHistoire = new HashSet<>();
    private Location place;
    private Mannequin corindon;

    PrisonDidacticiel(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
        this.file = new File(plugin.getDataFolder(), "prison-pnj.yml");
        this.cle = new NamespacedKey(plugin, "corindon");
    }

    void enable() {
        YamlConfiguration d = YamlConfiguration.loadConfiguration(file);
        List<Double> c = d.getDoubleList("corindon");
        if (c.size() >= 4) {
            place = new Location(null, c.get(0), c.get(1), c.get(2), c.get(3).floatValue(), 0f);
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // le monde prison est charge par Multiverse apres nous : on pose le PNJ un peu plus tard
        Bukkit.getScheduler().runTaskLater(plugin, this::poserCorindon, 100L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::suivre, 120L, 40L);
    }

    void disable() {
        if (corindon != null && corindon.isValid()) {
            corindon.remove();
        }
    }

    private static Component t(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    private String objectif(int etape) {
        List<String> o = reglages.tutoObjectifs;
        return etape >= 1 && etape <= o.size() ? o.get(etape - 1) : "";
    }

    // ---------- le PNJ ----------
    /** /prisonadmin corindon : le PNJ se pose la ou est le staff. */
    void deplacer(Location l) {
        place = l.clone();
        YamlConfiguration d = new YamlConfiguration();
        d.set("corindon", List.of(l.getX(), l.getY(), l.getZ(), (double) l.getYaw()));
        try {
            d.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("prison-pnj.yml non sauvegarde : " + e.getMessage());
        }
        poserCorindon();
    }

    private void poserCorindon() {
        World w = Bukkit.getWorld(reglages.monde);
        if (w == null || place == null) {
            return;
        }
        Location l = place.clone();
        l.setWorld(w);
        w.addPluginChunkTicket(l.getBlockX() >> 4, l.getBlockZ() >> 4, plugin);
        if (corindon != null && corindon.isValid()) {
            corindon.remove();
        }
        // un ancien Corindon reste parfois (arret brutal) : on l'enleve
        for (Entity old : w.getChunkAt(l.getBlockX() >> 4, l.getBlockZ() >> 4).getEntities()) {
            if (old.getPersistentDataContainer().has(cle, PersistentDataType.BYTE)) {
                old.remove();
            }
        }
        corindon = w.spawn(l, Mannequin.class, m -> {
            m.setPersistent(false);
            m.setInvulnerable(true);
            m.setSilent(true);
            m.setImmovable(true);
            m.setRemoveWhenFarAway(false);
            m.customName(t("LE DIRECTEUR CORINDON", RED).decorate(TextDecoration.BOLD));
            m.setCustomNameVisible(true);
            m.setDescription(t("▸ Clic : ton objectif", GRAY));
            m.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET));
            m.getEquipment().setItemInMainHand(new ItemStack(Material.BOOK));
            m.getPersistentDataContainer().set(cle, PersistentDataType.BYTE, (byte) 1);
        });
    }

    @EventHandler
    public void onClic(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !e.getRightClicked().getPersistentDataContainer().has(cle, PersistentDataType.BYTE)) {
            return;
        }
        e.setCancelled(true);
        Player p = e.getPlayer();
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        if (f.tuto >= 1 && f.tuto <= 3) {
            p.sendMessage(t("Directeur Corindon : ", RED).append(t("Au travail ! " + objectif(f.tuto), WHITE)));
        } else if (!reglages.tutoHistoire.isEmpty()) {
            p.sendMessage(t("Directeur Corindon : ", RED).append(t(reglages.tutoHistoire.get(reglages.tutoHistoire.size() - 1), WHITE)));
        }
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 0.8f, 0.7f);
    }

    // ---------- l'histoire ----------
    @EventHandler
    public void onMonde(PlayerChangedWorldEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> peutCommencer(e.getPlayer()), 30L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> peutCommencer(e.getPlayer()), 60L);
    }

    private void peutCommencer(Player p) {
        if (p.isOnline() && p.getWorld().getName().equals(reglages.monde) && joueurs.de(p.getUniqueId()).tuto == 0
                && enHistoire.add(p.getUniqueId())) {
            raconter(p, 0);
        }
    }

    /** Une phrase de l'histoire toutes les 4 s ; puis le 1er objectif. */
    private void raconter(Player p, int i) {
        if (!p.isOnline()) {
            enHistoire.remove(p.getUniqueId());
            return;
        }
        List<String> h = reglages.tutoHistoire;
        if (i < h.size()) {
            p.showTitle(Title.title(t("Directeur Corindon", RED).decorate(TextDecoration.BOLD), t(h.get(i), WHITE),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(3400), Duration.ofMillis(300))));
            p.sendMessage(t("Directeur Corindon : ", RED).append(t(h.get(i), WHITE)));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 0.8f, 0.6f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> raconter(p, i + 1), 80L);
            return;
        }
        enHistoire.remove(p.getUniqueId());
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        World w = p.getWorld();
        p.teleport(w.getSpawnLocation().add(0.5, 0, 0.5));
        etape(p, f, 1);
    }

    private void etape(Player p, PrisonJoueurs.Fiche f, int n) {
        f.tuto = n;
        f.tutoBlocs = f.blocs;
        f.tutoDollars = f.gagnesDollars;
        joueurs.change();
        if (n <= 3) {
            p.sendMessage(t("Objectif " + n + "/3 : ", GOLD).append(t(objectif(n), WHITE)));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
            return;
        }
        // fini : la recompense
        f.tokens += reglages.tutoRecompense;
        joueurs.change();
        p.showTitle(Title.title(t("Bien joué !", GREEN).decorate(TextDecoration.BOLD), t("+" + reglages.tutoRecompense + " tokens", GOLD)));
        p.sendMessage(t(reglages.tutoFin, WHITE));
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.2f);
    }

    /** Toutes les 2 s : l'objectif est-il fait ? Et on le rappelle en bas de l'ecran. */
    private void suivre() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().getName().equals(reglages.monde) || enHistoire.contains(p.getUniqueId())) {
                continue;
            }
            PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
            switch (f.tuto) {
                case 1 -> {
                    long faits = f.blocs - f.tutoBlocs;
                    if (faits >= 64) {
                        etape(p, f, 2);
                    } else {
                        p.sendActionBar(t("Objectif 1/3 : " + objectif(1) + " (" + faits + "/64)", GOLD));
                    }
                }
                case 2 -> {
                    if (f.gagnesDollars > f.tutoDollars) {
                        etape(p, f, 3);
                    } else {
                        p.sendActionBar(t("Objectif 2/3 : " + objectif(2), GOLD));
                    }
                }
                case 3 -> {
                    if (f.rang > 0 || f.prestige > 0) {
                        etape(p, f, 4);
                    } else {
                        p.sendActionBar(t("Objectif 3/3 : " + objectif(3), GOLD));
                    }
                }
                default -> {
                }
            }
        }
    }

    /** /prisonadmin didacticiel <joueur> : le refaire (tests). */
    void recommencer(PrisonJoueurs.Fiche f) {
        f.tuto = 0;
        joueurs.change();
    }
}
