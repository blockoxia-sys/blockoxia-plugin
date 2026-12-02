package fr.blockox.prison;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

/** ETAPE 3 : LE PRESTIGE ET LES RELIQUES (Matheo, 01/12).
 * - /prestige au dernier rang : menu « Es-tu sur ? ». On perd son rang (retour en A), ses dollars et ce qu'on a a vendre
 *   (inventaire et sac). On garde la pioche, les tokens, l'essence. On gagne un nom, des cles, des niveaux de pioche.
 * - LES RELIQUES (4 types : argent, XP, tokens, essence ; « tout » = les 4) :
 *   . de RANG : une par rang, a chaque passage (A-Z, 1A-1Z... 10A-10Z). A = +0,5 % sur tout, B a Y = +1 % chacun son
 *     type a tour de role, Z = +1 % sur tout ; +0,1 % par prestige passe.
 *   . de PRESTIGE : P1 a P4 = +5 % argent, XP, tokens, essence ; P5 = +5 % sur tout ; P6 a P10 pareil avec +10 %.
 *   . de QUETE : +1 % du type demande, quand le joueur a gagne LUI-MEME assez (les dons ne comptent pas).
 *   Elles se calculent (PrisonReglages.relique) : rien a sauvegarder, toujours juste.
 * Tout se gagne en jouant (regles de Mojang). */
final class PrisonPrestige implements Listener {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xFF6A6A;
    private static final int RETOUR = 49;

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;

    PrisonPrestige(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // les quetes de relique : verifiees toutes les 5 s (ce qu'on gagne change tout le temps)
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::verifierQuetes), 100L, 100L);
    }

    private static Component t(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    private static String pct(double v) {
        String s = String.format(Locale.FRANCE, "%.1f", v);
        return (s.endsWith(",0") ? s.substring(0, s.length() - 2) : s) + " %";
    }

    // ---------- les mots ----------
    /** « +1 % d'XP », « +0,5 % sur tout », « +5 % de tokens ». */
    String texte(PrisonReglages.Relique r) {
        if (r.type().equals("tout")) {
            return "+" + pct(r.bonus()) + " sur tout";
        }
        PrisonReglages.TypeRelique tr = reglages.typesRelique.get(r.type());
        String nom = tr == null ? r.type() : tr.nom();
        boolean voyelle = !nom.isEmpty() && "aeiouyéèêAEIOUYÉX".indexOf(nom.charAt(0)) >= 0;
        return "+" + pct(r.bonus()) + (voyelle ? " d'" : " de ") + nom;
    }

    private int couleur(String type) {
        PrisonReglages.TypeRelique tr = reglages.typesRelique.get(type);
        return tr == null ? GOLD : tr.couleur();
    }

    private static Material icone(String type) {
        return switch (type) {
            case "dollars" -> Material.GOLD_INGOT;
            case "xp" -> Material.EXPERIENCE_BOTTLE;
            case "tokens" -> Material.SUNFLOWER;
            case "essence" -> Material.AMETHYST_SHARD;
            default -> Material.NETHER_STAR;
        };
    }

    private void annoncer(Player p, String quoi, PrisonReglages.Relique r) {
        p.sendMessage(t("✦ " + quoi + " : ", GOLD).append(t(texte(r), couleur(r.type()))));
        p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.8f, 1.4f);
    }

    // ---------- les reliques de rang ----------
    /** Apres un nouveau rang : sa relique (calculee) et une cle de rang. message = false pour /rankupmax (resume a la fin). */
    void recompenseRang(Player p, boolean message) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        f.cles.merge("rankup", 1, Integer::sum);
        joueurs.change();
        if (message) {
            annoncer(p, "Relique du rang " + reglages.rangs.get(f.rang).lettre(), reglages.reliqueDeRang(f.rang, f.prestige));
        }
        verifierQuetes(p);
    }

    /** /rankupmax : un seul message pour toutes les reliques gagnees. */
    void resumeRangs(Player p, int combien) {
        if (combien > 0) {
            p.sendMessage(t("✦ " + combien + " relique" + (combien > 1 ? "s" : "") + " de rang gagnée"
                    + (combien > 1 ? "s" : "") + " ! (/reliques)", GOLD));
            p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.8f, 1.4f);
        }
    }

    // ---------- l'XP (bonus des reliques d'XP, et compte pour les quetes) ----------
    @EventHandler(ignoreCancelled = true)
    public void onXp(PlayerExpChangeEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().getName().equals(reglages.monde) || e.getAmount() <= 0) {
            return;
        }
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        double x = e.getAmount() * (1 + reglages.relique(f.id, f, "xp")) * (1 + reglages.bonusPet(f, "xp"));
        int n = (int) Math.floor(x) + (Math.random() < x - Math.floor(x) ? 1 : 0);
        e.setAmount(n);
        f.gagnesXp += n;
        joueurs.change();
    }

    // ---------- les quetes de relique ----------
    /** Ce que le joueur a gagne lui-meme pour cette quete. */
    private double avance(PrisonJoueurs.Fiche f, PrisonReglages.Quete q) {
        return switch (q.objectif()) {
            case "dollars" -> f.gagnesDollars;
            case "tokens" -> f.gagnesTokens;
            case "essence" -> f.gagnesEssence;
            case "xp" -> f.gagnesXp;
            default -> 0;
        };
    }

    void verifierQuetes(Player p) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        for (PrisonReglages.Quete q : reglages.quetes.values()) {
            if (!f.quetes.contains(q.id()) && avance(f, q) >= q.cible()) {
                f.quetes.add(q.id());
                joueurs.change();
                p.showTitle(Title.title(t("Quête de relique !", GOLD).decorate(TextDecoration.BOLD), t(q.texte(), WHITE),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(400))));
                annoncer(p, "Relique de quête", new PrisonReglages.Relique(q.type(), q.bonus()));
            }
        }
    }

    // ---------- le prestige ----------
    /** Ce qui manque pour le prestige, ou null si c'est possible. */
    private String manque(PrisonJoueurs.Fiche f) {
        if (f.prestige >= reglages.prestigeMax) {
            return "Tu as atteint le dernier prestige. Bravo, tu es une légende des Mines Rouges !";
        }
        int dernier = reglages.rangs.size() - 1;
        if (f.rang < dernier) {
            return "Il faut d'abord atteindre le rang " + reglages.nomRang(dernier) + ".";
        }
        double prix = reglages.prixRang(dernier, f.prestige);
        if (f.dollars < prix) {
            return "Il te manque " + reglages.argent(prix - f.dollars) + " pour t'évader.";
        }
        return null;
    }

    private static final class Confirmation implements InventoryHolder {
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final int OUI = 11, NON = 15;

    /** /prestige : le menu « Es-tu sur ? » qui dit ce qu'on perd et ce qu'on gagne (decision Q53). */
    void demander(Player p) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        String pasPret = manque(f);
        if (pasPret != null) {
            p.sendMessage(t(pasPret, RED));
            return;
        }
        int suivant = f.prestige + 1;
        Confirmation c = new Confirmation();
        c.inv = Bukkit.createInventory(c, 27, Component.text("Prestige " + suivant + " : es-tu sûr ?"));
        ItemStack oui = new ItemStack(Material.LIME_CONCRETE);
        ItemMeta m = oui.getItemMeta();
        m.displayName(t("Oui, je m'évade ! (Prestige " + suivant + ")", GREEN).decorate(TextDecoration.BOLD));
        List<Component> lore = new ArrayList<>();
        lore.add(t("Tu deviens : " + reglages.nomPrestige(suivant), GOLD));
        lore.add(Component.empty());
        lore.add(t("Tu perds :", RED));
        lore.add(t("• ton rang (tu repars au rang A)", WHITE));
        lore.add(t("• tes dollars, et ce que tu as à vendre (inventaire et sac)", WHITE));
        lore.add(Component.empty());
        lore.add(t("Tu gardes : ta pioche, tes tokens, ton essence, tes reliques", GREEN));
        lore.add(Component.empty());
        lore.add(t("Tu gagnes :", GOLD));
        PrisonReglages.Relique r = reglages.reliqueDePrestige(suivant);
        if (r != null) {
            lore.add(t("• la relique de prestige " + suivant + " : " + texte(r), WHITE));
        }
        lore.add(t("• des reliques de rang plus fortes (+" + pct(reglages.rangParPrestige) + " chacune)", WHITE));
        if (reglages.clesPrestige) {
            lore.add(t("• " + suivant + " clé" + (suivant > 1 ? "s" : "") + " de prestige", WHITE));
        }
        lore.add(t("• des niveaux de pioche en plus", WHITE));
        double mult = reglages.multiplicateurs.isEmpty() ? 1
                : reglages.multiplicateurs.get(Math.min(suivant, reglages.multiplicateurs.size()) - 1);
        lore.add(Component.empty());
        lore.add(t("Les rangs coûteront " + String.format(Locale.FRANCE, "%.2f", mult).replace(",00", "")
                + " fois plus cher.", GRAY));
        m.lore(lore);
        oui.setItemMeta(m);
        ItemStack non = new ItemStack(Material.RED_CONCRETE);
        ItemMeta n = non.getItemMeta();
        n.displayName(t("Non, je reste", RED).decorate(TextDecoration.BOLD));
        non.setItemMeta(n);
        c.inv.setItem(OUI, oui);
        c.inv.setItem(NON, non);
        p.openInventory(c.inv);
    }

    private void faire(Player p) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        if (manque(f) != null) {
            p.sendMessage(t(manque(f), RED));
            return;
        }
        // on retire ce qui se vend (inventaire et sac) : sinon on garderait des dollars d'avance
        PlayerInventory inv = p.getInventory();
        ItemStack[] contenu = inv.getStorageContents();
        for (int i = 0; i < contenu.length; i++) {
            ItemStack it = contenu[i];
            if (it != null && !it.hasItemMeta() && reglages.prix.getOrDefault(it.getType(), 0.0) > 0) {
                inv.setItem(i, null);
            }
        }
        f.contenuSac.clear();
        f.dollars = 0;
        f.rang = 0;
        f.prestige++;
        if (reglages.clesPrestige) {
            f.cles.merge("prestige", f.prestige, Integer::sum);
        }
        joueurs.change();
        String nom = reglages.nomPrestige(f.prestige);
        PrisonReglages.Relique r = reglages.reliqueDePrestige(f.prestige);
        if (r != null) {
            annoncer(p, "Relique de prestige " + f.prestige, r);
        }
        annoncer(p, "Relique du rang A", reglages.reliqueDeRang(0, f.prestige));
        p.showTitle(Title.title(t("PRESTIGE " + f.prestige, GOLD).decorate(TextDecoration.BOLD), t(nom, WHITE),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(700))));
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        feuDArtifice(p);
        Component annonce = t(p.getName() + " s'est évadé ! Prestige " + f.prestige + " : " + nom, GOLD);
        for (Player autre : p.getWorld().getPlayers()) {
            if (autre != p) {
                autre.sendMessage(annonce);
            }
        }
        verifierQuetes(p);
        // retour au spawn de la Prison, devant la mine A
        p.teleport(p.getWorld().getSpawnLocation().add(0.5, 0, 0.5));
    }

    private static void feuDArtifice(Player p) {
        Firework fw = p.getWorld().spawn(p.getLocation().add(0, 1, 0), Firework.class);
        FireworkMeta meta = fw.getFireworkMeta();
        meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(Color.RED, Color.ORANGE)
                .withFade(Color.YELLOW).flicker(true).build());
        meta.setPower(1);
        fw.setFireworkMeta(meta);
    }

    // ---------- le menu /reliques (Matheo, 01/12 : divise en 3) ----------
    /** Quelle page est ouverte : le sommaire, ou une des 3 parties. */
    private static final class Menu implements InventoryHolder {
        final String page;
        /** Pour la page des reliques de rang : quel passage (0 = A-Z, 1 = 1A-1Z...). */
        int passage;
        Inventory inv;

        Menu(String page) {
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final int CASE_RANG = 11, CASE_PRESTIGE = 13, CASE_QUETES = 15, AVANT = 45, APRES = 53;

    private ItemStack objet(Material m, Component nom, List<Component> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(nom);
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }

    /** Une ligne par type : « argent : +12,5 % » (part = 0 rang, 1 prestige, 2 quetes, -1 tout). */
    private List<Component> totaux(PrisonJoueurs.Fiche f, int part) {
        List<Component> l = new ArrayList<>();
        for (PrisonReglages.TypeRelique tr : reglages.typesRelique.values()) {
            double[] v = reglages.parts(f.id, f, tr.id());
            double x = part < 0 ? v[0] + v[1] + v[2] : v[part];
            l.add(t(tr.nom() + " : +" + pct(x), tr.couleur()));
        }
        return l;
    }

    void ouvrirReliques(Player p) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        Menu menu = new Menu("sommaire");
        menu.inv = Bukkit.createInventory(menu, 27, Component.text("Tes reliques"));
        List<Component> total = new ArrayList<>(List.of(t("Tous tes bonus, pour toujours :", WHITE)));
        total.addAll(totaux(f, -1));
        menu.inv.setItem(4, objet(Material.NETHER_STAR, t("Tes bonus", GOLD).decorate(TextDecoration.BOLD), total));
        List<Component> lr = new ArrayList<>(List.of(t("Une relique à chaque rang, à chaque passage.", WHITE)));
        lr.addAll(totaux(f, 0));
        lr.add(t("Clique pour voir", GRAY));
        menu.inv.setItem(CASE_RANG, objet(Material.IRON_BARS, t("Reliques de rang", GOLD).decorate(TextDecoration.BOLD), lr));
        List<Component> lp = new ArrayList<>(List.of(t("Une relique à chaque prestige.", WHITE)));
        lp.addAll(totaux(f, 1));
        lp.add(t("Clique pour voir", GRAY));
        menu.inv.setItem(CASE_PRESTIGE, objet(Material.TOTEM_OF_UNDYING, t("Reliques de prestige", GOLD).decorate(TextDecoration.BOLD), lp));
        List<Component> lq = new ArrayList<>(List.of(t("Finis des quêtes : " + f.quetes.stream()
                .filter(reglages.quetes::containsKey).count() + " / " + reglages.quetes.size(), WHITE)));
        lq.addAll(totaux(f, 2));
        lq.add(t("Clique pour voir", GRAY));
        menu.inv.setItem(CASE_QUETES, objet(Material.WRITABLE_BOOK, t("Reliques de quête", GOLD).decorate(TextDecoration.BOLD), lq));
        p.openInventory(menu.inv);
    }

    private ItemStack retour() {
        return objet(Material.ARROW, t("Retour", WHITE), List.of());
    }

    /** Les reliques de rang d'UN passage (0 = A-Z, 1 = 1A-1Z ... jusqu'au dernier prestige) ; fleches pour changer. */
    private void pageRang(Player p, int passage) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        passage = Math.max(0, Math.min(reglages.prestigeMax, passage));
        String premier = (passage == 0 ? "" : String.valueOf(passage)) + "A", dernier = (passage == 0 ? "" : String.valueOf(passage)) + "Z";
        Menu menu = new Menu("rang");
        menu.passage = passage;
        menu.inv = Bukkit.createInventory(menu, 54, Component.text("Reliques de rang " + premier + " à " + dernier));
        for (int n = 0; n < reglages.rangs.size() && n < 45; n++) {
            PrisonReglages.Relique r = reglages.reliqueDeRang(n, passage);
            // un passage deja fini : tout est a soi ; le passage en cours : jusqu'a son rang ; les suivants : rien encore
            boolean eue = passage < f.prestige || (passage == f.prestige && n <= f.rang);
            String lettre = (passage == 0 ? "" : String.valueOf(passage)) + reglages.rangs.get(n).lettre();
            menu.inv.setItem(n, objet(eue ? icone(r.type()) : Material.GRAY_DYE,
                    t("Relique du rang " + lettre, eue ? couleur(r.type()) : GRAY).decorate(TextDecoration.BOLD),
                    List.of(t(texte(r), eue ? WHITE : GRAY), t(eue ? "Obtenue !" : "Au rang " + lettre, eue ? GREEN : GRAY))));
        }
        List<Component> l = new ArrayList<>(List.of(t("Ce que te donnent toutes tes reliques de rang", WHITE),
                t("(ce passage et les précédents) :", WHITE)));
        l.addAll(totaux(f, 0));
        l.add(t("Chaque prestige les rend plus fortes : +" + pct(reglages.rangParPrestige) + " chacune.", GRAY));
        menu.inv.setItem(47, objet(Material.NETHER_STAR, t("Total des reliques de rang", GOLD), l));
        if (passage > 0) {
            String avant = (passage == 1 ? "" : String.valueOf(passage - 1));
            menu.inv.setItem(AVANT, objet(Material.SPECTRAL_ARROW, t("◀ Passage " + avant + "A à " + avant + "Z", WHITE), List.of()));
        }
        if (passage < reglages.prestigeMax) {
            menu.inv.setItem(APRES, objet(Material.SPECTRAL_ARROW, t("Passage " + (passage + 1) + "A à " + (passage + 1) + "Z ▶", WHITE),
                    List.of()));
        }
        menu.inv.setItem(RETOUR, retour());
        p.openInventory(menu.inv);
    }

    private void pagePrestige(Player p) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        Menu menu = new Menu("prestige");
        menu.inv = Bukkit.createInventory(menu, 54, Component.text("Reliques de prestige"));
        int[] cases = {11, 12, 13, 14, 15, 29, 30, 31, 32, 33};
        for (int k = 1; k <= reglages.reliquesPrestige.size() && k <= cases.length; k++) {
            PrisonReglages.Relique r = reglages.reliqueDePrestige(k);
            boolean eue = k <= f.prestige;
            menu.inv.setItem(cases[k - 1], objet(eue ? icone(r.type()) : Material.GRAY_DYE,
                    t("Relique du prestige " + k + " · " + reglages.nomPrestige(k), eue ? couleur(r.type()) : GRAY)
                            .decorate(TextDecoration.BOLD),
                    List.of(t(texte(r), eue ? WHITE : GRAY), t(eue ? "Obtenue !" : "Au prestige " + k, eue ? GREEN : GRAY))));
        }
        menu.inv.setItem(RETOUR, retour());
        p.openInventory(menu.inv);
    }

    private void pageQuetes(Player p) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        Menu menu = new Menu("quetes");
        menu.inv = Bukkit.createInventory(menu, 54, Component.text("Reliques de quête"));
        int[] cases = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40,
                41, 42, 43};
        int i = 0;
        for (PrisonReglages.Quete q : reglages.quetes.values()) {
            if (i >= cases.length) {
                break;
            }
            boolean fini = f.quetes.contains(q.id());
            PrisonReglages.Relique r = new PrisonReglages.Relique(q.type(), q.bonus());
            List<Component> lore = new ArrayList<>();
            lore.add(t("Relique : " + texte(r), couleur(q.type())));
            lore.add(fini ? t("Finie !", GREEN) : t("Avancée : " + PrisonReglages.nombre((long) Math.min(avance(f, q), q.cible()))
                    + " / " + PrisonReglages.nombre((long) q.cible()), GRAY));
            menu.inv.setItem(cases[i++], objet(fini ? icone(q.type()) : Material.GRAY_DYE,
                    t(q.texte(), fini ? GREEN : WHITE).decorate(TextDecoration.BOLD), lore));
        }
        menu.inv.setItem(RETOUR, retour());
        p.openInventory(menu.inv);
    }

    @EventHandler
    public void onClic(InventoryClickEvent e) {
        Object h = e.getInventory().getHolder();
        if (!(h instanceof Menu) && !(h instanceof Confirmation)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) {
            return;
        }
        if (h instanceof Confirmation) {
            if (e.getSlot() == OUI) {
                p.closeInventory();
                faire(p);
            } else if (e.getSlot() == NON) {
                p.closeInventory();
            }
            return;
        }
        Menu menu = (Menu) h;
        if (menu.page.equals("sommaire")) {
            switch (e.getSlot()) {
                case CASE_RANG -> pageRang(p, joueurs.de(p.getUniqueId()).prestige);
                case CASE_PRESTIGE -> pagePrestige(p);
                case CASE_QUETES -> pageQuetes(p);
                default -> {
                }
            }
        } else if (e.getSlot() == RETOUR) {
            ouvrirReliques(p);
        } else if (menu.page.equals("rang") && e.getSlot() == AVANT && menu.passage > 0) {
            pageRang(p, menu.passage - 1);
        } else if (menu.page.equals("rang") && e.getSlot() == APRES && menu.passage < reglages.prestigeMax) {
            pageRang(p, menu.passage + 1);
        }
    }

    @EventHandler
    public void onGlisser(InventoryDragEvent e) {
        Object h = e.getInventory().getHolder();
        if (h instanceof Menu || h instanceof Confirmation) {
            e.setCancelled(true);
        }
    }
}
