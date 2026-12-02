package fr.blockox.prison;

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
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

/** ETAPE 5 : L'ECHANGE SUR (decision Q39). /echange <joueur> envoie une demande ; l'autre clique ou fait /echange accepter.
 * Un menu pour deux : a gauche ce que JE donne, a droite ce que l'autre donne. On clique un objet de son inventaire pour
 * le poser, on le reclique pour le reprendre. Quand les DEUX ont clique « Pret », l'echange se fait. Tout changement
 * enleve les « Pret » (pas d'arnaque au dernier moment). Si quelqu'un ferme ou part, chacun recupere ses objets.
 * La pioche du prisonnier ne s'echange pas. Les objets poses sont SORTIS de l'inventaire : rien ne peut etre double. */
final class PrisonEchange implements Listener {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xFF6A6A;
    /** Les cases de chaque cote (4 colonnes x 5 lignes). */
    private static final int[] GAUCHE = {0, 1, 2, 3, 9, 10, 11, 12, 18, 19, 20, 21, 27, 28, 29, 30, 36, 37, 38, 39};
    private static final int[] DROITE = {5, 6, 7, 8, 14, 15, 16, 17, 23, 24, 25, 26, 32, 33, 34, 35, 41, 42, 43, 44};
    private static final int PRET = 45, ANNULER = 49, PRET_AUTRE = 53;

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonPioche pioche;
    /** Les demandes : celui qui est invite -> {qui l'invite, quand}. */
    private final Map<UUID, Object[]> demandes = new HashMap<>();
    private final Map<UUID, Echange> enCours = new HashMap<>();

    PrisonEchange(JavaPlugin plugin, PrisonReglages reglages, PrisonPioche pioche) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.pioche = pioche;
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    /** A l'arret du serveur : chacun recupere ses objets. */
    void disable() {
        for (Echange e : new ArrayList<>(enCours.values())) {
            annuler(e, "Le serveur s'arrête : échange annulé.");
        }
    }

    private static Component t(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    /** Un echange entre a et b. objets[0] = ce que donne a, objets[1] = ce que donne b. */
    private static final class Echange {
        final Player[] joueurs;
        final List<List<ItemStack>> objets = List.of(new ArrayList<>(), new ArrayList<>());
        final boolean[] pret = new boolean[2];
        final Vue[] vues = new Vue[2];
        boolean fini;

        Echange(Player a, Player b) {
            joueurs = new Player[]{a, b};
        }

        int cote(Player p) {
            return joueurs[0].equals(p) ? 0 : 1;
        }
    }

    /** La fenetre d'un des deux joueurs. */
    private static final class Vue implements InventoryHolder {
        final Echange echange;
        final int cote;
        Inventory inv;

        Vue(Echange echange, int cote) {
            this.echange = echange;
            this.cote = cote;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    // ---------- la demande ----------
    void commande(Player p, String[] args) {
        if (!p.getWorld().getName().equals(reglages.monde)) {
            p.sendMessage(t("Les échanges se font dans la Prison.", GRAY));
            return;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("accepter")) {
            accepter(p);
            return;
        }
        Player autre = args.length > 0 ? Bukkit.getPlayerExact(args[0]) : null;
        if (autre == null || autre.equals(p)) {
            p.sendMessage(t("/echange <joueur connecté>", GRAY));
            return;
        }
        if (!autre.getWorld().getName().equals(reglages.monde)) {
            p.sendMessage(t(autre.getName() + " n'est pas dans la Prison.", RED));
            return;
        }
        if (enCours.containsKey(p.getUniqueId()) || enCours.containsKey(autre.getUniqueId())) {
            p.sendMessage(t("Un de vous deux est déjà en train d'échanger.", RED));
            return;
        }
        demandes.put(autre.getUniqueId(), new Object[]{p.getUniqueId(), System.currentTimeMillis()});
        p.sendMessage(t("Demande d'échange envoyée à " + autre.getName() + ".", GREEN));
        autre.sendMessage(t(p.getName() + " veut échanger avec toi. ", GOLD)
                .append(t("[Accepter]", GREEN).decorate(TextDecoration.BOLD).clickEvent(ClickEvent.runCommand("/echange accepter")))
                .append(t(" (ou /echange accepter, pendant 60 s)", GRAY)));
        autre.playSound(autre.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
    }

    private void accepter(Player p) {
        Object[] d = demandes.remove(p.getUniqueId());
        Player autre = d == null ? null : Bukkit.getPlayer((UUID) d[0]);
        if (autre == null || System.currentTimeMillis() - (long) d[1] > 60_000) {
            p.sendMessage(t("Tu n'as pas de demande d'échange (ou elle a expiré).", RED));
            return;
        }
        if (enCours.containsKey(p.getUniqueId()) || enCours.containsKey(autre.getUniqueId())
                || !autre.getWorld().getName().equals(reglages.monde)) {
            p.sendMessage(t("L'échange n'est plus possible.", RED));
            return;
        }
        Echange e = new Echange(autre, p);
        enCours.put(autre.getUniqueId(), e);
        enCours.put(p.getUniqueId(), e);
        for (int c = 0; c < 2; c++) {
            Vue v = new Vue(e, c);
            v.inv = Bukkit.createInventory(v, 54, Component.text("Échange avec " + e.joueurs[1 - c].getName()));
            e.vues[c] = v;
        }
        dessiner(e);
        e.joueurs[0].openInventory(e.vues[0].inv);
        e.joueurs[1].openInventory(e.vues[1].inv);
    }

    // ---------- la fenetre ----------
    private static ItemStack bouton(Material m, Component nom, Component... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(nom);
        meta.lore(List.of(lore));
        it.setItemMeta(meta);
        return it;
    }

    private void dessiner(Echange e) {
        for (int c = 0; c < 2; c++) {
            Inventory inv = e.vues[c].inv;
            inv.clear();
            List<ItemStack> moi = e.objets.get(c), lui = e.objets.get(1 - c);
            for (int i = 0; i < moi.size() && i < GAUCHE.length; i++) {
                inv.setItem(GAUCHE[i], moi.get(i).clone());
            }
            for (int i = 0; i < lui.size() && i < DROITE.length; i++) {
                inv.setItem(DROITE[i], lui.get(i).clone());
            }
            ItemStack sep = bouton(Material.BLACK_STAINED_GLASS_PANE, t(" ", GRAY));
            for (int r = 0; r < 5; r++) {
                inv.setItem(r * 9 + 4, sep);
            }
            inv.setItem(PRET, e.pret[c] ? bouton(Material.LIME_CONCRETE, t("Tu es prêt ✔", GREEN), t("Clique pour annuler", GRAY))
                    : bouton(Material.RED_CONCRETE, t("Clique quand tu es prêt", WHITE), t("Les deux doivent être prêts.", GRAY)));
            inv.setItem(ANNULER, bouton(Material.BARRIER, t("Annuler l'échange", RED)));
            inv.setItem(PRET_AUTRE, e.pret[1 - c] ? bouton(Material.LIME_DYE, t(e.joueurs[1 - c].getName() + " est prêt ✔", GREEN))
                    : bouton(Material.GRAY_DYE, t(e.joueurs[1 - c].getName() + " n'est pas prêt", GRAY)));
        }
    }

    @EventHandler
    public void onClic(InventoryClickEvent ev) {
        if (!(ev.getInventory().getHolder() instanceof Vue v) || !(ev.getWhoClicked() instanceof Player p)) {
            return;
        }
        ev.setCancelled(true);
        Echange e = v.echange;
        if (e.fini || ev.getClickedInventory() == null) {
            return;
        }
        int c = v.cote;
        if (ev.getClickedInventory() != ev.getInventory()) {
            // poser un objet de son inventaire
            ItemStack it = ev.getCurrentItem();
            if (it == null || it.getType().isAir()) {
                return;
            }
            if (pioche.estLaPioche(it)) {
                p.sendMessage(t("Ta pioche ne s'échange pas.", RED));
                return;
            }
            if (e.objets.get(c).size() >= GAUCHE.length) {
                p.sendMessage(t("Plus de place dans l'échange.", RED));
                return;
            }
            e.objets.get(c).add(it.clone());
            p.getInventory().setItem(ev.getSlot(), null);
            changement(e);
            return;
        }
        int slot = ev.getSlot();
        if (slot == ANNULER) {
            annuler(e, p.getName() + " a annulé l'échange.");
            return;
        }
        if (slot == PRET) {
            e.pret[c] = !e.pret[c];
            if (e.pret[0] && e.pret[1]) {
                terminer(e);
            } else {
                dessiner(e);
            }
            return;
        }
        for (int i = 0; i < GAUCHE.length; i++) {
            if (GAUCHE[i] == slot && i < e.objets.get(c).size()) {
                // reprendre un objet pose (s'il ne rentre plus, il tombe a ses pieds : il n'est jamais perdu)
                ItemStack it = e.objets.get(c).remove(i);
                p.getInventory().addItem(it).values().forEach(r -> p.getWorld().dropItemNaturally(p.getLocation(), r));
                changement(e);
                return;
            }
        }
    }

    /** Un objet a bouge : on enleve les « Pret » (on ne peut pas changer apres que l'autre a dit oui). */
    private void changement(Echange e) {
        e.pret[0] = false;
        e.pret[1] = false;
        dessiner(e);
        for (Player j : e.joueurs) {
            j.playSound(j.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
        }
    }

    private void rendre(Player p, List<ItemStack> objets) {
        for (ItemStack it : objets) {
            p.getInventory().addItem(it).values().forEach(r -> p.getWorld().dropItemNaturally(p.getLocation(), r));
        }
        objets.clear();
    }

    private void terminer(Echange e) {
        e.fini = true;
        enCours.remove(e.joueurs[0].getUniqueId());
        enCours.remove(e.joueurs[1].getUniqueId());
        List<ItemStack> versA = new ArrayList<>(e.objets.get(1)), versB = new ArrayList<>(e.objets.get(0));
        e.objets.get(0).clear();
        e.objets.get(1).clear();
        rendre(e.joueurs[0], versA);
        rendre(e.joueurs[1], versB);
        for (Player j : e.joueurs) {
            j.closeInventory();
            j.sendMessage(t("Échange réussi !", GREEN));
            j.playSound(j.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        }
        plugin.getLogger().info("Echange " + e.joueurs[0].getName() + " <-> " + e.joueurs[1].getName() + " : " + versB.size()
                + " / " + versA.size() + " paquets");
    }

    private void annuler(Echange e, String pourquoi) {
        if (e.fini) {
            return;
        }
        e.fini = true;
        enCours.remove(e.joueurs[0].getUniqueId());
        enCours.remove(e.joueurs[1].getUniqueId());
        rendre(e.joueurs[0], e.objets.get(0));
        rendre(e.joueurs[1], e.objets.get(1));
        for (Player j : e.joueurs) {
            if (j.getOpenInventory().getTopInventory().getHolder() instanceof Vue) {
                j.closeInventory();
            }
            j.sendMessage(t(pourquoi + " Tu as récupéré tes objets.", GRAY));
        }
    }

    @EventHandler
    public void onFermer(InventoryCloseEvent ev) {
        if (ev.getInventory().getHolder() instanceof Vue v && !v.echange.fini) {
            Player p = (Player) ev.getPlayer();
            // un tick plus tard : on ne ferme pas une fenetre pendant qu'elle se ferme
            Bukkit.getScheduler().runTask(plugin, () -> annuler(v.echange, p.getName() + " a fermé l'échange."));
        }
    }

    @EventHandler
    public void onGlisser(InventoryDragEvent ev) {
        if (ev.getInventory().getHolder() instanceof Vue) {
            ev.setCancelled(true);
        }
    }

    @EventHandler
    public void onPart(PlayerQuitEvent ev) {
        demandes.remove(ev.getPlayer().getUniqueId());
        Echange e = enCours.get(ev.getPlayer().getUniqueId());
        if (e != null) {
            annuler(e, ev.getPlayer().getName() + " est parti.");
        }
    }
}
