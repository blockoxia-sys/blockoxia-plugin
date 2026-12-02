package fr.blockox.prison;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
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
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** ETAPE 4 : LES CAISSES ET LES LOOTBOX (Matheo, 01/12).
 * - Les CAISSES (vote, vote party, rang, prestige, cosmetique) sont POSEES dans le monde (au /warp caisses). Clic droit
 *   avec une cle : l'ouvrir (Maj : 10 d'un coup). Clic gauche : voir les lots et leurs chances. Les cles se gagnent en
 *   jouant : chaque rang, chaque prestige, les votes, la vote party.
 * - Les LOOTBOX (commune, rare, epique, legendaire, ultime) sont des OBJETS trouves en minant (+ Chercheur de lootbox, + bloc
 *   chanceux). Clic droit avec : l'ouvrir.
 * - AUCUNE caisse ni lootbox ne s'achete : ni euros, ni gemmes, ni coins (regles de Mojang, decision n15).
 * - Lots : dollars (minutes de gains a SON rang), tokens, essence, boosts, une cle, une lootbox. Chances affichees. */
final class PrisonCaisses implements Listener {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xFF6A6A;
    private static final int[] CASES = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
    private static final int CASE_BOOSTS = 4;

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final NamespacedKey cleLootbox;
    private final File file;
    /** Les caisses posees : « monde;x;y;z » -> id de la caisse. */
    private final Map<String, String> posees = new LinkedHashMap<>();
    private final Map<String, TextDisplay> panneaux = new HashMap<>();
    private PrisonPets pets;

    PrisonCaisses(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
        this.cleLootbox = new NamespacedKey(plugin, "lootbox");
        this.file = new File(plugin.getDataFolder(), "prison-caisses.yml");
    }

    void enable() {
        // une ligne par caisse : « monde;x;y;z;caisse » (un nom de monde peut contenir « _ », pas « ; »)
        for (String ligne : YamlConfiguration.loadConfiguration(file).getStringList("caisses")) {
            int i = ligne.lastIndexOf(';');
            if (i > 0) {
                posees.put(ligne.substring(0, i), ligne.substring(i + 1));
            }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::panneaux, 100L, 100L);
    }

    /** Etape 7 : pour les lots « pet ». */
    void pets(PrisonPets pets) {
        this.pets = pets;
    }

    void disable() {
        panneaux.values().forEach(d -> {
            if (d.isValid()) {
                d.remove();
            }
        });
        panneaux.clear();
    }

    private void sauver() {
        YamlConfiguration d = new YamlConfiguration();
        List<String> lignes = new ArrayList<>();
        posees.forEach((k, v) -> lignes.add(k + ";" + v));
        d.set("caisses", lignes);
        try {
            d.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("prison-caisses.yml non sauvegarde : " + e.getMessage());
        }
    }

    private static String cle(Block b) {
        return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ();
    }

    private static Component t(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    private static String nombre(double n) {
        return n == Math.floor(n) ? PrisonReglages.nombre((long) n) : String.format(Locale.FRANCE, "%.1f", n);
    }

    private String nomCourt(String id) {
        PrisonReglages.Caisse c = reglages.caisses.get(id);
        return c == null ? id : c.nom();
    }

    /** « Dollars : 5 min de gains », « 50 tokens », « Boost ×2 ventes 15 min », « 1 Lootbox rare ». */
    String texte(PrisonReglages.Lot l) {
        return switch (l.type()) {
            case "dollars" -> "Dollars : " + nombre(l.minutes()) + " min de gains à ton rang";
            case "tokens" -> nombre(l.nombre()) + " tokens";
            case "essence" -> nombre(l.nombre()) + " essence";
            case "boost" -> "Boost ×" + nombre(l.multiplicateur()) + (l.sur().equals("tokens") ? " tokens " : " ventes ")
                    + nombre(l.minutes()) + " min";
            case "cle" -> nombre(l.nombre()) + " clé « " + nomCourt(l.caisse()) + " »";
            case "lootbox" -> nombre(l.nombre()) + " " + nomCourt(l.caisse());
            case "pet" -> pets == null ? "Un pet" : pets.nomRarete(l.caisse());
            default -> l.type();
        };
    }

    // ---------- les boosts ----------
    /** « ×2 ventes 12:30 » pour le tableau ; null si aucun boost. */
    String boostsTexte(PrisonJoueurs.Fiche f) {
        List<String> l = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Map.Entry<String, double[]> e : f.boosts.entrySet()) {
            double[] b = e.getValue();
            if (b[1] > now) {
                long s = (long) ((b[1] - now) / 1000);
                l.add("×" + nombre(b[0]) + (e.getKey().equals("tokens") ? " tokens " : " ventes ")
                        + String.format("%d:%02d", s / 60, s % 60));
            }
        }
        return l.isEmpty() ? null : String.join("  ", l);
    }

    /** Le meme boost (ou plus faible) : on rallonge ; plus fort : il remplace (sans perdre de temps). */
    private void ajouterBoost(PrisonJoueurs.Fiche f, String sur, double mult, double minutes) {
        long now = System.currentTimeMillis();
        double[] b = f.boosts.get(sur);
        long ajout = (long) (minutes * 60_000);
        if (b != null && b[1] > now) {
            if (mult <= b[0]) {
                b[1] += ajout;
            } else {
                f.boosts.put(sur, new double[]{mult, b[1] + ajout});
            }
        } else {
            f.boosts.put(sur, new double[]{mult, now + ajout});
        }
    }

    // ---------- les lootbox (objets) ----------
    /** L'objet « Lootbox rare » (x n). */
    ItemStack objetLootbox(String id, int n) {
        PrisonReglages.Caisse c = reglages.caisses.get(id);
        ItemStack it = new ItemStack(c == null ? Material.CHEST : c.objet());
        // une boite de shulker ne s'empile pas (1 max) : on lui donne une pile de 64 (Matheo, 01/12)
        it.setData(DataComponentTypes.MAX_STACK_SIZE, 64);
        it.setAmount(Math.max(1, Math.min(64, n)));
        ItemMeta m = it.getItemMeta();
        m.displayName(t(c == null ? id : c.nom(), c == null ? GOLD : c.couleur()).decorate(TextDecoration.BOLD));
        List<Component> lore = new ArrayList<>();
        lore.add(t("Clic droit pour l'ouvrir (Maj : tout le paquet)", GOLD));
        if (c != null) {
            for (PrisonReglages.Lot l : c.lots()) {
                lore.add(t("  " + nombre(l.chance()) + " % · " + texte(l), GRAY));
            }
        }
        m.lore(lore);
        m.addItemFlags(ItemFlag.values());
        m.getPersistentDataContainer().set(cleLootbox, PersistentDataType.STRING, id);
        it.setItemMeta(m);
        return it;
    }

    String idLootbox(ItemStack it) {
        return it == null || !it.hasItemMeta() ? null
                : it.getItemMeta().getPersistentDataContainer().get(cleLootbox, PersistentDataType.STRING);
    }

    /** Donne des lootbox dans l'inventaire ; s'il est plein, elles vont dans le /storage (pas par terre). */
    void donnerLootbox(Player p, String id, int n) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        while (n > 0) {
            int paquet = Math.min(64, n);
            n -= paquet;
            for (ItemStack reste : p.getInventory().addItem(objetLootbox(id, paquet)).values()) {
                f.stockage.merge(id, (long) reste.getAmount(), Long::sum);
                joueurs.change();
            }
        }
    }

    // ---------- le /storage (Matheo, 01/12) : ranger ses lootbox, voir ses cles ----------
    private static final int CASE_RANGER = 49;

    private static final class Stockage implements InventoryHolder {
        final Map<Integer, String> lootbox = new HashMap<>();
        final Map<Integer, String> cles = new HashMap<>();
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    void ouvrirStockage(Player p) {
        Stockage st = new Stockage();
        st.inv = Bukkit.createInventory(st, 54, Component.text("Ton stockage"));
        remplirStockage(p, st);
        p.openInventory(st.inv);
    }

    /** Les cases d'une ligne, centrees : 5 objets sur la ligne 1 -> 11 a 15. */
    private static int caseCentree(int ligne, int i, int combien) {
        return ligne * 9 + (9 - Math.min(9, combien)) / 2 + i;
    }

    private void remplirStockage(Player p, Stockage st) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        st.inv.clear();
        st.lootbox.clear();
        st.cles.clear();
        ItemStack info = new ItemStack(Material.CHEST);
        ItemMeta im = info.getItemMeta();
        im.displayName(t("Ton stockage", GOLD).decorate(TextDecoration.BOLD));
        im.lore(List.of(t("En haut : tes clés (à utiliser au /warp caisses).", GRAY),
                t("En bas : tes lootbox rangées.", GRAY),
                t("Clique une lootbox de ton inventaire pour la ranger.", GRAY)));
        info.setItemMeta(im);
        st.inv.setItem(4, info);
        List<String> idsC = idsCaisses();
        for (int i = 0; i < idsC.size() && i < 9; i++) {
            String id = idsC.get(i);
            PrisonReglages.Caisse c = reglages.caisses.get(id);
            int a = f.cles.getOrDefault(id, 0);
            ItemStack it = new ItemStack(a > 0 ? Material.TRIPWIRE_HOOK : Material.GRAY_DYE);
            ItemMeta m = it.getItemMeta();
            m.displayName(t("Clé « " + c.nom() + " »", a > 0 ? c.couleur() : GRAY).decorate(TextDecoration.BOLD));
            m.lore(List.of(t("Tu en as : " + PrisonReglages.nombre(a), a > 0 ? GREEN : GRAY),
                    t(c.bientot() ? "Bientôt !" : "Ouvre la caisse au /warp caisses (clic droit).", GRAY)));
            m.addItemFlags(ItemFlag.values());
            it.setItemMeta(m);
            it.setAmount(Math.max(1, Math.min(64, a)));
            int slot = caseCentree(2, i, idsC.size());
            st.inv.setItem(slot, it);
            st.cles.put(slot, id);
        }
        List<String> idsL = idsLootbox();
        for (int i = 0; i < idsL.size() && i < 9; i++) {
            String id = idsL.get(i);
            PrisonReglages.Caisse c = reglages.caisses.get(id);
            long a = f.stockage.getOrDefault(id, 0L);
            ItemStack it = a > 0 ? objetLootbox(id, (int) Math.min(64, a)) : new ItemStack(Material.GRAY_DYE);
            ItemMeta m = it.getItemMeta();
            m.displayName(t(c.nom(), a > 0 ? c.couleur() : GRAY).decorate(TextDecoration.BOLD));
            List<Component> lore = new ArrayList<>();
            lore.add(t("Rangées : " + PrisonReglages.nombre(a), a > 0 ? GREEN : GRAY));
            if (c.bientot()) {
                lore.add(t("Bientôt !", GRAY));
            } else if (a > 0) {
                lore.add(t("Clic gauche : en reprendre (64 max)", GOLD));
                lore.add(t("Clic droit : en ouvrir 1 · Maj + clic droit : 10", GOLD));
            }
            m.lore(lore);
            it.setItemMeta(m);
            int slot = caseCentree(4, i, idsL.size());
            st.inv.setItem(slot, it);
            st.lootbox.put(slot, id);
        }
        ItemStack ranger = new ItemStack(Material.HOPPER);
        ItemMeta rm = ranger.getItemMeta();
        rm.displayName(t("Tout ranger", GREEN).decorate(TextDecoration.BOLD));
        rm.lore(List.of(t("Range toutes les lootbox de ton inventaire.", GRAY)));
        ranger.setItemMeta(rm);
        st.inv.setItem(CASE_RANGER, ranger);
    }

    /** Range une pile de lootbox (case de l'inventaire du joueur). Rend true si c'en etait une. */
    private boolean ranger(Player p, int slot) {
        ItemStack it = p.getInventory().getItem(slot);
        String id = idLootbox(it);
        if (id == null) {
            return false;
        }
        joueurs.de(p.getUniqueId()).stockage.merge(id, (long) it.getAmount(), Long::sum);
        p.getInventory().setItem(slot, null);
        joueurs.change();
        return true;
    }

    @EventHandler
    public void onStockage(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Stockage st) || !(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        e.setCancelled(true);
        if (e.getClickedInventory() == null) {
            return;
        }
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        if (e.getClickedInventory() != e.getInventory()) {
            // un clic dans son propre inventaire : on range la lootbox cliquee
            if (ranger(p, e.getSlot())) {
                p.playSound(p.getLocation(), Sound.BLOCK_BARREL_CLOSE, 0.7f, 1.3f);
                remplirStockage(p, st);
            }
            return;
        }
        int slot = e.getSlot();
        if (slot == CASE_RANGER) {
            int n = 0;
            for (int i = 0; i < p.getInventory().getSize(); i++) {
                if (ranger(p, i)) {
                    n++;
                }
            }
            p.playSound(p.getLocation(), n > 0 ? Sound.BLOCK_BARREL_CLOSE : Sound.ENTITY_VILLAGER_NO, 0.7f, 1.2f);
            remplirStockage(p, st);
            return;
        }
        if (st.cles.containsKey(slot)) {
            p.sendMessage(t("Tes clés s'utilisent directement aux caisses : /warp caisses", GRAY));
            return;
        }
        String id = st.lootbox.get(slot);
        PrisonReglages.Caisse c = id == null ? null : reglages.caisses.get(id);
        long a = id == null ? 0 : f.stockage.getOrDefault(id, 0L);
        if (c == null || a <= 0) {
            return;
        }
        if (e.isRightClick()) {
            if (c.bientot()) {
                p.sendMessage(t("Cette lootbox s'ouvrira bientôt !", GRAY));
                return;
            }
            if (!p.getWorld().getName().equals(reglages.monde)) {
                p.sendMessage(t("Ouvre-la dans la Prison.", GRAY));
                return;
            }
            int n = (int) Math.min(a, e.isShiftClick() ? 10 : 1);
            f.stockage.put(id, a - n);
            ouvrirN(p, c, n);
        } else {
            int n = (int) Math.min(64, a);
            int reste = 0;
            for (ItemStack r : p.getInventory().addItem(objetLootbox(id, n)).values()) {
                reste += r.getAmount();
            }
            f.stockage.put(id, a - n + reste);
            joueurs.change();
            if (reste == n) {
                p.sendMessage(t("Ton inventaire est plein.", RED));
            }
        }
        remplirStockage(p, st);
    }

    @EventHandler
    public void onStockageGlisser(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Stockage) {
            e.setCancelled(true);
        }
    }

    // ---------- ouvrir ----------
    private PrisonReglages.Lot tirer(PrisonReglages.Caisse c) {
        double total = 0;
        for (PrisonReglages.Lot l : c.lots()) {
            total += Math.max(0, l.chance());
        }
        double x = ThreadLocalRandom.current().nextDouble() * total;
        for (PrisonReglages.Lot l : c.lots()) {
            x -= Math.max(0, l.chance());
            if (x < 0) {
                return l;
            }
        }
        return c.lots().isEmpty() ? null : c.lots().get(c.lots().size() - 1);
    }

    /** Donne un lot. Ce qu'on gagne compte pour les quetes de relique (c'est gagne en jouant). */
    private void donner(Player p, PrisonJoueurs.Fiche f, PrisonReglages.Lot l) {
        switch (l.type()) {
            case "dollars" -> {
                double gain = reglages.gainParMinute(f.rang, f.prestige) * l.minutes();
                f.dollars += gain;
                f.gagnesDollars += gain;
            }
            case "tokens" -> {
                f.tokens += (long) l.nombre();
                f.gagnesTokens += (long) l.nombre();
            }
            case "essence" -> {
                f.essence += (long) l.nombre();
                f.gagnesEssence += (long) l.nombre();
            }
            case "boost" -> ajouterBoost(f, l.sur(), l.multiplicateur(), l.minutes());
            case "cle" -> f.cles.merge(l.caisse(), (int) l.nombre(), Integer::sum);
            case "lootbox" -> donnerLootbox(p, l.caisse(), (int) l.nombre());
            case "pet" -> {
                if (pets != null) {
                    pets.donner(p, l.caisse());
                }
            }
            default -> {
            }
        }
    }

    /** Ouvre n fois la caisse (ou lootbox) c, et dit ce qu'on a gagne. */
    private void ouvrirN(Player p, PrisonReglages.Caisse c, int n) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        Map<String, Integer> gagne = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            PrisonReglages.Lot l = tirer(c);
            if (l != null) {
                donner(p, f, l);
                gagne.merge(texte(l), 1, Integer::sum);
            }
        }
        joueurs.change();
        if (n == 1 && gagne.size() == 1) {
            p.showTitle(Title.title(t(c.nom(), c.couleur()).decorate(TextDecoration.BOLD), t(gagne.keySet().iterator().next(), WHITE),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1800), Duration.ofMillis(400))));
        }
        p.sendMessage(t(c.nom() + (n > 1 ? " ×" + n : "") + " :", c.couleur()));
        gagne.forEach((lot, k) -> p.sendMessage(t("  • " + lot + (k > 1 ? " (×" + k + ")" : ""), WHITE)));
        p.playSound(p.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.8f, 1.2f);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.5f);
    }

    /** Ouvre une caisse posee avec ses cles (jusqu'a fois). */
    private void ouvrirAvecCle(Player p, PrisonReglages.Caisse c, int fois) {
        if (c.bientot()) {
            p.sendMessage(t(c.nom() + " : bientôt !", GRAY));
            return;
        }
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        int a = f.cles.getOrDefault(c.id(), 0);
        int n = Math.min(a, fois);
        if (n <= 0) {
            p.sendMessage(t("Il te faut une clé « " + c.nom() + " ».", RED));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            return;
        }
        f.cles.put(c.id(), a - n);
        ouvrirN(p, c, n);
    }

    // ---------- clics : caisses posees et lootbox ----------
    @EventHandler(priority = EventPriority.HIGH)
    public void onClic(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player p = e.getPlayer();
        Block b = e.getClickedBlock();
        String id = b == null ? null : posees.get(cle(b));
        if (id != null) {
            e.setCancelled(true);
            PrisonReglages.Caisse c = reglages.caisses.get(id);
            if (c == null) {
                return;
            }
            if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
                ouvrirAvecCle(p, c, p.isSneaking() ? 10 : 1);
            } else if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
                apercu(p, c);
            }
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack main = p.getInventory().getItemInMainHand();
        String lb = idLootbox(main);
        if (lb == null) {
            return;
        }
        e.setCancelled(true);
        PrisonReglages.Caisse c = reglages.caisses.get(lb);
        if (c == null || c.bientot()) {
            p.sendMessage(t("Cette lootbox s'ouvrira bientôt !", GRAY));
            return;
        }
        if (!p.getWorld().getName().equals(reglages.monde)) {
            p.sendMessage(t("Ouvre-la dans la Prison.", GRAY));
            return;
        }
        int n = p.isSneaking() ? main.getAmount() : 1;
        main.setAmount(main.getAmount() - n);
        p.getInventory().setItemInMainHand(main.getAmount() <= 0 ? null : main);
        ouvrirN(p, c, n);
    }

    /** On ne casse pas une caisse posee (on la retire avec /prisonadmin caisse retirer). */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCasser(BlockBreakEvent e) {
        if (posees.containsKey(cle(e.getBlock()))) {
            e.setCancelled(true);
        }
    }

    // ---------- les apercus et le menu /cles ----------
    private static final class Menu implements InventoryHolder {
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private ItemStack carte(PrisonReglages.Caisse c, PrisonJoueurs.Fiche f) {
        int a = f.cles.getOrDefault(c.id(), 0);
        ItemStack it = new ItemStack(c.bientot() ? Material.BARRIER : c.lootbox() ? c.objet() : a > 0 ? Material.ENDER_CHEST
                : Material.CHEST);
        ItemMeta m = it.getItemMeta();
        m.displayName(t(c.nom(), c.bientot() ? GRAY : c.couleur()).decorate(TextDecoration.BOLD));
        List<Component> lore = new ArrayList<>();
        if (c.bientot()) {
            lore.add(t("Bientôt !", GRAY));
        } else {
            lore.add(c.lootbox() ? t("Trouvée en minant. Clic droit avec pour l'ouvrir.", WHITE)
                    : t("Tes clés : " + a + "  ·  à ouvrir au /warp caisses", a > 0 ? GREEN : GRAY));
            lore.add(Component.empty());
            lore.add(t("Ce que tu peux gagner :", WHITE));
            for (PrisonReglages.Lot l : c.lots()) {
                lore.add(t("  " + nombre(l.chance()) + " % · " + texte(l), GRAY));
            }
        }
        m.lore(lore);
        m.addItemFlags(ItemFlag.values());
        it.setItemMeta(m);
        if (!c.lootbox() && a > 0) {
            it.setAmount(Math.min(64, a));
        }
        return it;
    }

    /** Clic gauche sur une caisse posee : ses lots, et ses chances. */
    private void apercu(Player p, PrisonReglages.Caisse c) {
        Menu menu = new Menu();
        menu.inv = Bukkit.createInventory(menu, 27, Component.text(c.nom()));
        menu.inv.setItem(13, carte(c, joueurs.de(p.getUniqueId())));
        p.openInventory(menu.inv);
    }

    /** /cles : tes cles de caisses, tes boosts, et ce que contiennent les caisses et les lootbox. */
    void ouvrirMenu(Player p) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        Menu menu = new Menu();
        menu.inv = Bukkit.createInventory(menu, 36, Component.text("Tes clés et lootbox"));
        String boosts = boostsTexte(f);
        ItemStack info = new ItemStack(Material.CLOCK);
        ItemMeta im = info.getItemMeta();
        im.displayName(t("Tes boosts", GOLD).decorate(TextDecoration.BOLD));
        im.lore(List.of(t(boosts == null ? "Aucun boost pour l'instant." : boosts, boosts == null ? GRAY : GREEN),
                t("Caisses : ouvre-les au /warp caisses avec tes clés.", GRAY),
                t("Lootbox : trouvées en minant, clic droit pour les ouvrir.", GRAY)));
        info.setItemMeta(im);
        menu.inv.setItem(CASE_BOOSTS, info);
        int i = 0;
        for (PrisonReglages.Caisse c : reglages.caisses.values()) {
            if (i < CASES.length) {
                menu.inv.setItem(CASES[i++], carte(c, f));
            }
        }
        p.openInventory(menu.inv);
    }

    @EventHandler
    public void onMenu(InventoryClickEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onGlisser(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }

    // ---------- les panneaux au-dessus des caisses ----------
    private void panneaux() {
        for (Map.Entry<String, String> e : posees.entrySet()) {
            String[] k = e.getKey().split(";");
            World w = Bukkit.getWorld(k[0]);
            if (w == null) {
                continue;
            }
            int x = Integer.parseInt(k[1]), y = Integer.parseInt(k[2]), z = Integer.parseInt(k[3]);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            PrisonReglages.Caisse c = reglages.caisses.get(e.getValue());
            Component texte = c == null ? t("?", GRAY) : t(c.nom(), c.couleur()).decorate(TextDecoration.BOLD)
                    .append(Component.newline())
                    .append(t(c.bientot() ? "Bientôt !" : "Clic droit : ouvrir · Clic gauche : voir", GRAY));
            TextDisplay d = panneaux.get(e.getKey());
            if (d == null || !d.isValid()) {
                d = w.spawn(new Location(w, x + 0.5, y + 1.4, z + 0.5), TextDisplay.class, td -> {
                    td.setPersistent(false);
                    td.setBillboard(Display.Billboard.CENTER);
                    td.setAlignment(TextDisplay.TextAlignment.CENTER);
                });
                panneaux.put(e.getKey(), d);
            }
            d.text(texte);
        }
    }

    // ---------- pour le staff ----------
    /** Pose (ou change) une caisse sur ce bloc : il devient un coffre de l'Ender. */
    boolean poser(Block b, String id) {
        PrisonReglages.Caisse c = reglages.caisses.get(id);
        if (c == null || c.lootbox()) {
            return false;
        }
        b.setType(Material.ENDER_CHEST);
        posees.put(cle(b), id);
        TextDisplay d = panneaux.remove(cle(b));
        if (d != null && d.isValid()) {
            d.remove();
        }
        sauver();
        return true;
    }

    boolean retirer(Block b) {
        String id = posees.remove(cle(b));
        TextDisplay d = panneaux.remove(cle(b));
        if (d != null && d.isValid()) {
            d.remove();
        }
        sauver();
        return id != null;
    }

    /** Donne des cles d'une caisse (staff, ou le plugin de vote : /prisonadmin cle <joueur> vote). */
    boolean donnerCles(PrisonJoueurs.Fiche f, String id, int n) {
        PrisonReglages.Caisse c = reglages.caisses.get(id);
        if (c == null || c.lootbox() || n <= 0) {
            return false;
        }
        f.cles.merge(id, n, Integer::sum);
        joueurs.change();
        return true;
    }

    /** Les caisses (pas les lootbox), pour la liste du staff. */
    List<String> idsCaisses() {
        return reglages.caisses.values().stream().filter(c -> !c.lootbox()).map(PrisonReglages.Caisse::id).toList();
    }

    List<String> idsLootbox() {
        return reglages.caisses.values().stream().filter(PrisonReglages.Caisse::lootbox).map(PrisonReglages.Caisse::id).toList();
    }
}
