package fr.blockox.prison;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Les mines de la Prison dans le monde : on ne casse QUE dans les mines (et seulement si son rang le permet), les
 * objets vont directement dans l'inventaire, et chaque mine se remplit toute seule (toutes les X minutes ou des que
 * X % est mine, avec un compte a rebours a l'ecran). Les zones des mines sont dans prison-mines.yml (faites avec
 * /prisonadmin mine ...), leurs blocs et leurs temps dans prison.yml. */
final class PrisonMines implements Listener {
    static final String ADMIN = "blockoxia.prison.admin";
    private static final int GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GOLD = 0xFFB320, GREEN = 0x55E08A, RED = 0xFF6A6A;

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final PrisonRecolte recolte;
    private PrisonCellules cellules;
    private final File file;
    final Map<String, Mine> mines = new LinkedHashMap<>();
    private final Map<UUID, Long> dernierAvis = new HashMap<>();
    /** Les deux coins choisis par chaque admin avant /prisonadmin mine creer. */
    final Map<UUID, Location[]> coins = new HashMap<>();
    private final Map<String, TextDisplay> panneaux = new HashMap<>();

    PrisonMines(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs, PrisonRecolte recolte) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
        this.recolte = recolte;
        this.file = new File(plugin.getDataFolder(), "prison-mines.yml");
    }

    void enable() {
        charger();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            seconde();
            panneaux();
        }, 200L, 20L);
        // le % mine : on regarde les cases vides de chaque mine toutes les 2 s
        Bukkit.getScheduler().runTaskTimer(plugin, () -> mines.values().forEach(m -> m.mesurer(plugin)), 200L, 40L);
        // Multiverse charge le monde prison APRES notre plugin : on remplit les mines une fois le serveur pret
        Bukkit.getScheduler().runTaskLater(plugin, () -> mines.values().forEach(this::remplir), 100L);
    }

    // ---------- sauvegarde des zones ----------
    private void charger() {
        YamlConfiguration d = YamlConfiguration.loadConfiguration(file);
        for (String lettre : d.getKeys(false)) {
            ConfigurationSection s = d.getConfigurationSection(lettre);
            if (s == null) {
                continue;
            }
            List<Integer> a = s.getIntegerList("a"), b = s.getIntegerList("b");
            List<Double> r = s.getDoubleList("arrivee");
            if (a.size() < 3 || b.size() < 3) {
                continue;
            }
            String monde = s.getString("monde", reglages.monde);
            Mine m = new Mine(lettre, monde, a.get(0), a.get(1), a.get(2), b.get(0), b.get(1), b.get(2), null);
            if (r.size() >= 5) {
                m.arrivee = new Location(null, r.get(0), r.get(1), r.get(2), r.get(3).floatValue(), r.get(4).floatValue());
            }
            mines.put(lettre, m);
        }
    }

    /** Etape 6 : pour laisser construire dans les cellules. */
    void cellules(PrisonCellules cellules) {
        this.cellules = cellules;
    }

    void sauver() {
        YamlConfiguration d = new YamlConfiguration();
        for (Mine m : mines.values()) {
            d.set(m.lettre + ".monde", m.monde);
            d.set(m.lettre + ".a", List.of(m.x1, m.y1, m.z1));
            d.set(m.lettre + ".b", List.of(m.x2, m.y2, m.z2));
            if (m.arrivee != null) {
                d.set(m.lettre + ".arrivee", List.of(m.arrivee.getX(), m.arrivee.getY(), m.arrivee.getZ(),
                        (double) m.arrivee.getYaw(), (double) m.arrivee.getPitch()));
            }
        }
        try {
            d.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("prison-mines.yml non sauvegarde : " + e.getMessage());
        }
    }

    /** Le point d'arrivee, avec son monde (charge a la demande : Multiverse le charge apres nous). */
    Location arrivee(Mine m) {
        World w = Bukkit.getWorld(m.monde);
        if (w == null || m.arrivee == null) {
            return null;
        }
        Location l = m.arrivee.clone();
        l.setWorld(w);
        return l;
    }

    void remplir(Mine m) {
        PrisonReglages.TypeMine type = reglages.types.get(m.lettre);
        if (type == null) {
            plugin.getLogger().warning("La mine " + m.lettre + " n'a pas de blocs dans prison.yml");
            return;
        }
        m.arrivee = arrivee(m) != null ? arrivee(m) : m.arrivee;
        // (une HashMap : si quelqu'un met le meme bloc aux deux, ca ne plante pas)
        Map<Material, Double> rares = new HashMap<>();
        rares.put(reglages.blocChanceux, reglages.chanceChanceux);
        rares.put(reglages.blocEmeraude, reglages.chanceEmeraude);
        m.remplir(plugin, type, rares, null);
    }

    // ---------- chaque seconde : remplissage et compte a rebours ----------
    private void seconde() {
        long now = System.currentTimeMillis();
        for (Mine m : mines.values()) {
            PrisonReglages.TypeMine type = reglages.types.get(m.lettre);
            if (type == null || m.enCours || Bukkit.getWorld(m.monde) == null) {
                continue;
            }
            if (m.rebours < 0) {
                boolean temps = m.dernierRemplissage > 0 && now - m.dernierRemplissage >= type.minutes() * 60_000;
                boolean seuil = type.seuil() > 0 && m.partMinee() >= type.seuil();
                if (temps || seuil) {
                    m.rebours = reglages.compteARebours;
                } else {
                    continue;
                }
            }
            List<Player> proches = new ArrayList<>();
            for (Player p : Bukkit.getWorld(m.monde).getPlayers()) {
                if (m.dedans(p.getLocation(), 6)) {
                    proches.add(p);
                }
            }
            if (m.rebours <= 0) {
                for (Player p : proches) {
                    p.sendActionBar(Component.text(reglages.texte("remplissage", "lettre", m.lettre), TextColor.color(GOLD)));
                    p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.4f);
                }
                remplir(m);
            } else {
                for (Player p : proches) {
                    p.showTitle(Title.title(Component.text(String.valueOf(m.rebours), TextColor.color(GOLD)).decorate(TextDecoration.BOLD),
                            Component.text(reglages.texte("remplissage", "lettre", m.lettre), TextColor.color(WHITE)),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ofMillis(200))));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.5f);
                }
                m.rebours--;
            }
        }
    }

    // ---------- le panneau au-dessus de chaque mine (Matheo, 01/12 : "au milieu de la mine pour que tout le monde le voie") ----------
    /** Un texte flottant au-dessus du centre de chaque mine : son nom, le % mine, le temps avant le remplissage.
     * Non sauvegarde dans le monde (setPersistent false) : il ne s'empile pas a chaque redemarrage. */
    private void panneaux() {
        for (Mine m : mines.values()) {
            World w = Bukkit.getWorld(m.monde);
            if (w == null) {
                continue;
            }
            double cx = (m.x1 + m.x2 + 1) / 2.0, cz = (m.z1 + m.z2 + 1) / 2.0;
            // on ne charge pas un morceau de monde juste pour un panneau : il apparait quand quelqu'un est a cote
            if (!w.isChunkLoaded((int) Math.floor(cx) >> 4, (int) Math.floor(cz) >> 4)) {
                continue;
            }
            TextDisplay d = panneaux.get(m.lettre);
            if (d == null || !d.isValid()) {
                Location l = new Location(w, cx, m.y2 + 5, cz);
                d = w.spawn(l, TextDisplay.class, t -> {
                    t.setPersistent(false);
                    t.setBillboard(Display.Billboard.CENTER);
                    t.setAlignment(TextDisplay.TextAlignment.CENTER);
                    t.setViewRange(2.5f);
                    t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.5f, 2.5f, 2.5f),
                            new AxisAngle4f()));
                });
                panneaux.put(m.lettre, d);
            }
            d.text(textePanneau(m));
        }
    }

    private Component textePanneau(Mine m) {
        boolean pvp = m.lettre.equals(PrisonReglages.MINE_PVP);
        PrisonReglages.Rang r = reglages.rangs.get(Math.max(0, reglages.indexRang(m.lettre)));
        Component etat;
        if (m.enCours) {
            etat = Component.text("Remplissage…", TextColor.color(GOLD));
        } else if (m.rebours >= 0) {
            etat = Component.text("Remplissage dans " + Math.max(0, m.rebours) + " s !", TextColor.color(RED));
        } else {
            long s = secondesAvant(m);
            etat = Component.text("Remplissage dans ", TextColor.color(GRAY))
                    .append(Component.text(String.format("%d:%02d", s / 60, s % 60), TextColor.color(WHITE)));
        }
        return Component.text("MINE " + m.lettre, TextColor.color(pvp ? RED : GOLD)).decorate(TextDecoration.BOLD)
                .append(Component.text(pvp ? " · combat ! (/pvp)" : " · " + r.zone(), TextColor.color(GRAY)))
                .append(Component.newline())
                .append(Component.text((int) Math.floor(m.partMinee() * 100) + " % miné", TextColor.color(GREEN)))
                .append(Component.newline())
                .append(etat);
    }

    /** A l'arret : on retire les panneaux (ils seront recrees au demarrage). */
    void disable() {
        for (TextDisplay d : panneaux.values()) {
            if (d.isValid()) {
                d.remove();
            }
        }
        panneaux.clear();
    }

    /** Secondes avant le prochain remplissage par le temps (pour le tableau). */
    long secondesAvant(Mine m) {
        PrisonReglages.TypeMine type = reglages.types.get(m.lettre);
        if (type == null || m.dernierRemplissage == 0) {
            return 0;
        }
        return Math.max(0, (long) (type.minutes() * 60) - (System.currentTimeMillis() - m.dernierRemplissage) / 1000);
    }

    Mine mineDe(Block b) {
        for (Mine m : mines.values()) {
            if (m.contient(b)) {
                return m;
            }
        }
        return null;
    }

    /** La mine ou se trouve le joueur (ou juste au-dessus), pour le tableau. */
    Mine mineOu(Player p) {
        for (Mine m : mines.values()) {
            if (m.dedans(p.getLocation(), 3)) {
                return m;
            }
        }
        return null;
    }

    private boolean dansPrison(World w) {
        return w.getName().equals(reglages.monde);
    }

    private static boolean constructeur(Player p) {
        return p.hasPermission(ADMIN) && p.getGameMode() == GameMode.CREATIVE;
    }

    private void avis(Player p, String texte) {
        long now = System.currentTimeMillis();
        if (now - dernierAvis.getOrDefault(p.getUniqueId(), 0L) < 3000) {
            return;
        }
        dernierAvis.put(p.getUniqueId(), now);
        p.sendActionBar(Component.text(texte, TextColor.color(RED)));
    }

    // ---------- miner ----------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        if (!dansPrison(b.getWorld())) {
            return;
        }
        Mine m = mineDe(b);
        if (constructeur(p)) {
            // le staff en creatif casse librement (le % mine se mesure dans le monde : ca compte aussi)
            return;
        }
        if (m == null) {
            // etape 6 : dans SA cellule (ou celle d'un ami), on casse normalement, avec les objets du bloc
            if (cellules != null && cellules.peutConstruire(p, b)) {
                return;
            }
            e.setCancelled(true);
            avis(p, reglages.texte("interdit"));
            return;
        }
        if (m.enCours) {
            e.setCancelled(true);
            return;
        }
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        int requis = reglages.indexRang(m.lettre);
        if (requis > f.rang) {
            e.setCancelled(true);
            avis(p, reglages.texte("rang-trop-bas", "rang", reglages.nomRang(requis)));
            return;
        }
        // ce que rapporte le bloc (et les pouvoirs de la pioche) : PrisonRecolte
        e.setDropItems(false);
        recolte.casser(p, b, m);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (dansPrison(e.getBlock().getWorld()) && !constructeur(e.getPlayer())
                && !(cellules != null && cellules.peutConstruire(e.getPlayer(), e.getBlock()))) {
            e.setCancelled(true);
        }
    }

    // ---------- le menu /mines ----------
    private static final class MenuMines implements InventoryHolder {
        final Map<Integer, String> cases = new HashMap<>();
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static Component txt(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    void ouvrirMenu(Player p) {
        MenuMines menu = new MenuMines();
        int lignes = Math.max(1, Math.min(6, (reglages.rangs.size() + 8) / 9));
        menu.inv = Bukkit.createInventory(menu, lignes * 9, Component.text("Les mines"));
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        for (int i = 0; i < reglages.rangs.size() && i < lignes * 9; i++) {
            PrisonReglages.Rang r = reglages.rangs.get(i);
            PrisonReglages.TypeMine type = reglages.types.get(r.lettre());
            Material icone = type == null ? Material.STONE : type.blocs().keySet().iterator().next();
            boolean ouverte = i <= f.rang;
            boolean construite = mines.containsKey(r.lettre());
            ItemStack it = new ItemStack(ouverte ? icone : Material.IRON_BARS);
            ItemMeta meta = it.getItemMeta();
            meta.displayName(txt("Mine " + r.lettre() + " · " + r.zone(), ouverte ? GREEN : GRAY).decorate(TextDecoration.BOLD));
            List<Component> lore = new ArrayList<>();
            if (!ouverte) {
                lore.add(txt("Il te faut le rang " + reglages.nomRang(i), RED));
            } else if (!construite) {
                lore.add(txt(reglages.texte("mine-fermee"), GRAY));
            } else {
                lore.add(txt("Clique pour y aller", WHITE));
            }
            meta.lore(lore);
            it.setItemMeta(meta);
            menu.inv.setItem(i, it);
            if (ouverte && construite) {
                menu.cases.put(i, r.lettre());
            }
        }
        p.openInventory(menu.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuMines menu)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) {
            return;
        }
        String lettre = menu.cases.get(e.getSlot());
        Mine m = lettre == null ? null : mines.get(lettre);
        Location l = m == null ? null : arrivee(m);
        if (l != null) {
            p.closeInventory();
            p.teleport(l);
            p.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.3f);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MenuMines) {
            e.setCancelled(true);
        }
    }

    // ---------- outils du staff ----------
    /** Cree (ou remplace) la mine d'une lettre entre deux coins, avec un point d'arrivee. */
    void creer(String lettre, Location a, Location b, Location arrivee) {
        Mine m = new Mine(lettre, a.getWorld().getName(), a.getBlockX(), a.getBlockY(), a.getBlockZ(), b.getBlockX(),
                b.getBlockY(), b.getBlockZ(), arrivee);
        mines.put(lettre, m);
        sauver();
        remplir(m);
    }

    /** MINES DE TEST (en attendant la map de l'equipe) : une carriere par rang, cote a cote, entouree de bedrock, a la
     * taille ecrite dans prison.yml. Construites une par une, chunks charges en arriere-plan (sinon le serveur bloque).
     * Rend le nombre de mines a construire ; quiDit recoit un message a la fin. */
    int minesDeTest(World w, CommandSender quiDit) {
        List<PrisonReglages.TypeMine> types = new ArrayList<>(reglages.types.values());
        construireTest(w, types, 0, 0, quiDit);
        return types.size();
    }

    private void construireTest(World w, List<PrisonReglages.TypeMine> types, int i, int x, CommandSender quiDit) {
        if (i >= types.size()) {
            quiDit.sendMessage("Les " + types.size() + " mines de test sont construites.");
            return;
        }
        PrisonReglages.TypeMine t = types.get(i);
        final int haut = 120, z0 = 0;
        int bas = haut - t.profondeur() + 1;
        int xa = x, xb = x + t.largeur() - 1, zb = z0 + t.longueur() - 1;
        Mine zone = new Mine(t.lettre(), w.getName(), xa, bas, z0, xb, haut, zb, null);
        zone.chargerPuis(plugin, w, 1, () -> {
            for (int y = bas - 1; y <= haut; y++) {
                for (int a = xa - 1; a <= xb + 1; a++) {
                    for (int k = z0 - 1; k <= zb + 1; k++) {
                        if (a == xa - 1 || a == xb + 1 || k == z0 - 1 || k == zb + 1 || y == bas - 1) {
                            w.getBlockAt(a, y, k).setType(Material.BEDROCK, false);
                        }
                    }
                }
            }
            zone.lacher(plugin, w, 1);
            Location arr = new Location(w, xa + t.largeur() / 2.0 + 0.5, haut + 1, z0 - 0.5, 0f, 20f);
            creer(t.lettre(), new Location(w, xa, bas, z0), new Location(w, xb, haut, zb), arr);
            Bukkit.getScheduler().runTaskLater(plugin, () -> construireTest(w, types, i + 1, x + t.largeur() + 10, quiDit), 10L);
        });
    }
}
