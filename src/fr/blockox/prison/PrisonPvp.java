package fr.blockox.prison;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

/** ETAPE 5 : LA MINE PVP (decisions Q61, Q62 et n12).
 * - /pvp : on choisit sa MISE (au moins 5 % de ses tokens ou de son essence), puis on entre. Des le rang A.
 * - Dans la mine PvP, et seulement la, les joueurs qui ont mise peuvent se taper. Celui qui te tue prend ta mise.
 * - EN COMBAT pendant 30 s apres chaque coup (donne ou recu). Se deconnecter, faire /hub ou se teleporter en combat =
 *   fuir : le dernier qui t'a tape prend ta mise, et tu perds 2 fois ta mise EN PLUS (jamais en dessous de 0).
 * - Sortir sans etre en combat : on recupere sa mise. On ne perd JAMAIS ses objets. */
final class PrisonPvp implements Listener {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xFF6A6A;
    private static final double[] PARTS = {0.05, 0.10, 0.25, 0.50};

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final PrisonMines mines;
    /** Qui est en combat jusqu'a quand, et qui l'a tape en dernier. */
    private final Map<UUID, Long> combatJusqua = new HashMap<>();
    private final Map<UUID, UUID> dernierCoup = new HashMap<>();
    /** Ceux qui sont morts dans la Prison : ils y reapparaissent (au spawn). */
    private final List<UUID> mortsIci = new ArrayList<>();

    PrisonPvp(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs, PrisonMines mines) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
        this.mines = mines;
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::surveiller, 40L, 10L);
    }

    private static Component t(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    private Mine mine() {
        return mines.mines.get(PrisonReglages.MINE_PVP);
    }

    /** Dans la zone de combat : la mine PvP et 4 blocs autour. */
    boolean dansZone(Location l) {
        Mine m = mine();
        return m != null && l.getWorld() != null && m.dedans(l, 4);
    }

    boolean enCombat(Player p) {
        return combatJusqua.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    private long solde(PrisonJoueurs.Fiche f, String monnaie) {
        return monnaie.equals("essence") ? f.essence : f.tokens;
    }

    private void ajouter(PrisonJoueurs.Fiche f, String monnaie, long n) {
        if (monnaie.equals("essence")) {
            f.essence = Math.max(0, f.essence + n);
        } else {
            f.tokens = Math.max(0, f.tokens + n);
        }
    }

    // ---------- entrer : la mise ----------
    private static final class MenuMise implements InventoryHolder {
        final Map<Integer, Object[]> choix = new HashMap<>();
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    /** /pvp : si on a deja mise, on y retourne ; sinon le menu de la mise. */
    void commande(Player p) {
        Mine m = mine();
        Location arrivee = m == null ? null : mines.arrivee(m);
        if (arrivee == null) {
            p.sendMessage(t("La mine PvP n'est pas encore construite.", GRAY));
            return;
        }
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        if (f.mise > 0) {
            p.teleport(arrivee);
            return;
        }
        MenuMise menu = new MenuMise();
        menu.inv = Bukkit.createInventory(menu, 27, Component.text("Ta mise pour la mine PvP"));
        int ligne = 0;
        for (String monnaie : reglages.monnaiesPvp) {
            long a = solde(f, monnaie);
            for (int i = 0; i < PARTS.length; i++) {
                long mise = (long) Math.floor(a * PARTS[i]);
                boolean ok = PARTS[i] >= reglages.miseMin && mise >= 1;
                ItemStack it = new ItemStack(ok ? (monnaie.equals("essence") ? Material.AMETHYST_SHARD : Material.SUNFLOWER)
                        : Material.GRAY_DYE);
                ItemMeta meta = it.getItemMeta();
                meta.displayName(t("Miser " + Math.round(PARTS[i] * 100) + " % de ton " + monnaie, ok ? GOLD : GRAY)
                        .decorate(TextDecoration.BOLD));
                meta.lore(List.of(t(ok ? "Mise : " + PrisonReglages.nombre(mise) + " " + monnaie : "Pas assez de " + monnaie, ok ? WHITE : GRAY),
                        t("Celui qui te tue la prend.", GRAY), t("Tu la récupères en sortant (hors combat).", GRAY)));
                it.setItemMeta(meta);
                // une ligne par monnaie : cases 1, 3, 5, 7 (tokens) puis 10, 12, 14, 16 (essence)
                int slot = ligne * 9 + 1 + i * 2;
                menu.inv.setItem(slot, it);
                if (ok) {
                    menu.choix.put(slot, new Object[]{monnaie, mise});
                }
            }
            ligne++;
        }
        ItemStack info = new ItemStack(Material.IRON_SWORD);
        ItemMeta im = info.getItemMeta();
        im.displayName(t("La mine PvP", RED).decorate(TextDecoration.BOLD));
        im.lore(List.of(t("Les meilleurs blocs… mais on peut s'y battre !", WHITE),
                t("En combat 30 s après chaque coup.", GRAY),
                t("Fuir en combat (déconnexion, /hub…) = tu perds ta mise", GRAY),
                t("et " + Math.round(reglages.penalitePvp) + " fois ta mise en plus.", GRAY),
                t("Tu ne perds jamais tes objets.", GREEN)));
        info.setItemMeta(im);
        menu.inv.setItem(22, info);
        p.openInventory(menu.inv);
    }

    @EventHandler
    public void onMenu(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuMise menu)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) {
            return;
        }
        Object[] c = menu.choix.get(e.getSlot());
        if (c == null) {
            return;
        }
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        String monnaie = (String) c[0];
        long mise = (long) c[1];
        if (f.mise > 0 || solde(f, monnaie) < mise) {
            p.closeInventory();
            return;
        }
        ajouter(f, monnaie, -mise);
        f.miseMonnaie = monnaie;
        f.mise = mise;
        joueurs.change();
        p.closeInventory();
        Location arrivee = mines.arrivee(mine());
        if (arrivee != null) {
            p.teleport(arrivee);
        }
        p.sendMessage(t("Tu mises " + PrisonReglages.nombre(mise) + " " + monnaie + ". Bonne chance !", GOLD));
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1f, 1f);
    }

    @EventHandler
    public void onMenuGlisser(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MenuMise) {
            e.setCancelled(true);
        }
    }

    // ---------- se battre ----------
    /** Appele par PrisonModule (qui annule tous les degats de la Prison) : ce coup-la est-il permis ? */
    boolean autorise(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victime)) {
            return false;
        }
        Player attaquant = e.getDamager() instanceof Player p ? p
                : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player p2 ? p2 : null;
        if (attaquant == null || attaquant.equals(victime) || !dansZone(victime.getLocation()) || !dansZone(attaquant.getLocation())) {
            return false;
        }
        if (joueurs.de(victime.getUniqueId()).mise <= 0 || joueurs.de(attaquant.getUniqueId()).mise <= 0) {
            return false;
        }
        long fin = System.currentTimeMillis() + reglages.combatSecondes * 1000L;
        combatJusqua.put(victime.getUniqueId(), fin);
        combatJusqua.put(attaquant.getUniqueId(), fin);
        dernierCoup.put(victime.getUniqueId(), attaquant.getUniqueId());
        return true;
    }

    /** Donne la mise de perdant a gagnant (dans la meme monnaie). */
    private void transferer(PrisonJoueurs.Fiche perdant, UUID gagnant, String raison) {
        if (perdant.mise <= 0 || perdant.miseMonnaie == null) {
            return;
        }
        if (gagnant != null) {
            PrisonJoueurs.Fiche g = joueurs.de(gagnant);
            ajouter(g, perdant.miseMonnaie, perdant.mise);
            Player gp = Bukkit.getPlayer(gagnant);
            if (gp != null) {
                gp.sendMessage(t("+" + PrisonReglages.nombre(perdant.mise) + " " + perdant.miseMonnaie + " (" + raison + ")", GREEN));
                gp.playSound(gp.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
            }
        }
        perdant.mise = 0;
        perdant.miseMonnaie = null;
        joueurs.change();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMort(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().getName().equals(reglages.monde)) {
            return;
        }
        // on ne perd JAMAIS ses objets (decision n12)
        e.setKeepInventory(true);
        e.getDrops().clear();
        e.setKeepLevel(true);
        e.setDroppedExp(0);
        mortsIci.add(p.getUniqueId());
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        UUID tueur = p.getKiller() != null ? p.getKiller().getUniqueId() : enCombat(p) ? dernierCoup.get(p.getUniqueId()) : null;
        if (f.mise > 0) {
            long mise = f.mise;
            String monnaie = f.miseMonnaie;
            transferer(f, tueur, "tu as gagné le combat contre " + p.getName());
            p.sendMessage(t("Tu as perdu ta mise (" + PrisonReglages.nombre(mise) + " " + monnaie + ").", RED));
        }
        combatJusqua.remove(p.getUniqueId());
        dernierCoup.remove(p.getUniqueId());
    }

    @EventHandler
    public void onRetour(PlayerRespawnEvent e) {
        if (mortsIci.remove(e.getPlayer().getUniqueId())) {
            World w = Bukkit.getWorld(reglages.monde);
            if (w != null) {
                e.setRespawnLocation(w.getSpawnLocation().add(0.5, 0, 0.5));
            }
        }
    }

    // ---------- fuir ----------
    /** Fuir en combat : le dernier qui a tape prend la mise, et le fuyard perd penalite x la mise en plus. */
    private void fuite(Player p, String comment) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        if (f.mise <= 0) {
            return;
        }
        long mise = f.mise;
        String monnaie = f.miseMonnaie;
        transferer(f, dernierCoup.get(p.getUniqueId()), p.getName() + " a fui le combat");
        long penalite = Math.round(mise * reglages.penalitePvp);
        ajouter(f, monnaie, -penalite);
        joueurs.change();
        joueurs.journal(p, "fuite PvP (" + comment + ") : mise " + mise + " " + monnaie + " + penalite " + penalite);
        combatJusqua.remove(p.getUniqueId());
        dernierCoup.remove(p.getUniqueId());
        if (p.isOnline()) {
            p.sendMessage(t("Tu as fui un combat ! Tu perds ta mise et " + PrisonReglages.nombre(penalite) + " " + monnaie
                    + " en plus.", RED));
        }
    }

    @EventHandler
    public void onPart(PlayerQuitEvent e) {
        if (enCombat(e.getPlayer())) {
            fuite(e.getPlayer(), "deconnexion");
        }
        combatJusqua.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        // /hub, /spawn, /warp, /prison... en combat, pour sortir de la zone = fuir (decision n12)
        if (enCombat(e.getPlayer()) && dansZone(e.getFrom()) && (e.getTo() == null || !dansZone(e.getTo()))) {
            fuite(e.getPlayer(), "teleportation");
        }
    }

    /** Toutes les 1/2 s : on garde la zone (il faut avoir mise), on rend la mise a qui sort sans combat. */
    private void surveiller() {
        World w = Bukkit.getWorld(reglages.monde);
        if (w == null || mine() == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
            boolean dedans = p.getWorld().equals(w) && dansZone(p.getLocation());
            boolean staff = p.hasPermission(PrisonMines.ADMIN) && p.getGameMode() == GameMode.CREATIVE;
            if (dedans && f.mise <= 0 && !staff && !p.isDead()) {
                p.teleport(w.getSpawnLocation().add(0.5, 0, 0.5));
                p.sendMessage(t("Pour entrer dans la mine PvP, fais /pvp et choisis ta mise.", GOLD));
            } else if (!dedans && f.mise > 0 && !p.isDead()) {
                if (enCombat(p)) {
                    fuite(p, "sortie de la zone");
                } else {
                    ajouter(f, f.miseMonnaie == null ? "tokens" : f.miseMonnaie, f.mise);
                    p.sendMessage(t("Tu sors de la mine PvP : tu récupères ta mise (" + PrisonReglages.nombre(f.mise) + " "
                            + f.miseMonnaie + ").", GREEN));
                    f.mise = 0;
                    f.miseMonnaie = null;
                    joueurs.change();
                }
            }
            Long fin = combatJusqua.get(p.getUniqueId());
            if (fin != null && fin > now) {
                p.sendActionBar(t("⚔ En combat : " + ((fin - now) / 1000 + 1) + " s — si tu fuis, tu perds ta mise !", RED));
            } else if (fin != null) {
                combatJusqua.remove(p.getUniqueId());
                p.sendActionBar(t("Tu n'es plus en combat.", GREEN));
            }
        }
    }
}
