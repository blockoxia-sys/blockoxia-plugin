package fr.blockox.prison;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Tool;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.set.RegistrySet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.BlockType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** LA PIOCHE DU PRISONNIER (kit de depart Q14, etape 2 : ses ameliorations).
 * - Pioche en bois incassable, donnee en entrant dans la Prison. Elle ne quitte jamais l'inventaire (ni jetee, ni rangee).
 * - Elle est « le bon outil » pour tous les blocs des mines (composant Tool) : la vitesse ne depend que d'Efficacite.
 * - /pioche ou Maj + clic droit : le menu des ameliorations, payees en TOKENS (gagnes en minant).
 *   La table d'enchantement marche jusqu'a Efficacite V : ses niveaux comptent comme les premiers (decision n7).
 * - Le sac a dos s'achete aussi ici (en tokens, jamais en vrai argent : decision n16). */
final class PrisonPioche implements Listener {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xFF6A6A;
    /** Les cases du menu ou vont les ameliorations (3 lignes de 7, au centre). */
    private static final int[] CASES = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
    private static final int CASE_SAC = 49, CASE_INFO = 4;

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final NamespacedKey cle;

    PrisonPioche(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
        this.cle = new NamespacedKey(plugin, "pioche_prison");
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // Hate (quand on tient la pioche) et Vision nocturne (dans la Prison) : rafraichis toutes les 2 s
        Bukkit.getScheduler().runTaskTimer(plugin, this::effets, 60L, 40L);
    }

    private static Component t(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    boolean estLaPioche(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(cle, PersistentDataType.BYTE);
    }

    private ItemStack fabriquer() {
        ItemStack it = new ItemStack(Material.WOODEN_PICKAXE);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(t("Pioche du prisonnier", GOLD));
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(cle, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack trouver(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (estLaPioche(it)) {
                return it;
            }
        }
        return null;
    }

    /** Donne la pioche si le joueur est dans la Prison et ne l'a pas ; sinon la met a jour (niveaux, outil). */
    void verifier(Player p) {
        if (!p.getWorld().getName().equals(reglages.monde) || p.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        ItemStack it = trouver(p);
        if (it == null && estLaPioche(p.getItemOnCursor())) {
            return;
        }
        if (it == null) {
            it = fabriquer();
            if (!p.getInventory().addItem(it).isEmpty()) {
                return;
            }
            p.sendMessage(t("Voici ta pioche. Au travail, prisonnier !", GOLD));
            it = trouver(p);
        }
        if (it != null) {
            mettreAJour(p, it);
        }
    }

    /** Recopie les niveaux du joueur sur sa pioche : Efficacite (vrai enchantement), le texte, le composant Tool.
     * Si la table d'enchantement a donne plus (Efficacite/Fortune), ce niveau-la compte (decision n7). */
    private void mettreAJour(Player p, ItemStack it) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        int effTable = it.getEnchantmentLevel(Enchantment.EFFICIENCY), forTable = it.getEnchantmentLevel(Enchantment.FORTUNE);
        if (effTable > f.niveau("efficacite")) {
            f.niveaux.put("efficacite", effTable);
            joueurs.change();
        }
        if (forTable > f.niveau("fortune")) {
            f.niveaux.put("fortune", forTable);
            joueurs.change();
        }
        if (f.niveau("efficacite") > 0) {
            it.addUnsafeEnchantment(Enchantment.EFFICIENCY, f.niveau("efficacite"));
        }
        ItemMeta meta = it.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(t("Incassable. Elle mine tout.", GRAY));
        for (PrisonReglages.Amelioration a : reglages.ameliorations.values()) {
            int n = f.niveau(a.id());
            if (n > 0 && !a.id().equals("efficacite")) {
                lore.add(t(a.nom() + " " + n, WHITE));
            }
        }
        lore.add(t("Maj + clic droit : améliorer", GOLD));
        meta.lore(lore);
        it.setItemMeta(meta);
        // « bon outil » pour tous les blocs des mines, meme en bois (vitesse du bois : 2 ; Efficacite s'ajoute)
        List<BlockType> blocs = new ArrayList<>();
        for (Material m : reglages.blocsDesMines) {
            blocs.add(m.asBlockType());
        }
        if (!blocs.isEmpty()) {
            it.setData(DataComponentTypes.TOOL, Tool.tool().defaultMiningSpeed(1f).damagePerBlock(0)
                    .addRule(Tool.rule(RegistrySet.keySetFromValues(RegistryKey.BLOCK, blocs), 2f, TriState.TRUE)).build());
        }
    }

    private void effets() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().getName().equals(reglages.monde)) {
                continue;
            }
            PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
            int hate = f.niveau("hate");
            if (hate > 0 && estLaPioche(p.getInventory().getItemInMainHand())) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, hate - 1, true, false, true));
            }
            if (f.niveau("vision-nocturne") > 0) {
                // plus de 10 s : sinon l'ecran clignote quand l'effet va finir
                p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 300, 0, true, false, false));
            }
        }
    }

    // ---------- le menu des ameliorations ----------
    private static final class Menu implements InventoryHolder {
        final Map<Integer, String> cases = new HashMap<>();
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    /** Ce que fait l'amelioration a ce niveau, en mots simples (pour le menu). */
    private String effet(PrisonReglages.Amelioration a, int n) {
        if (n <= 0) {
            return "rien pour l'instant";
        }
        return switch (a.id()) {
            case "efficacite" -> "Efficacité " + n;
            case "fortune" -> "×" + pourcent(1 + a.parNiveau() * n, false) + " objets";
            case "hate" -> "Hâte " + n;
            case "marchand" -> "+" + pourcent(a.parNiveau() * n, true) + " sur tes ventes";
            case "token-finder" -> "+" + pourcent(a.parNiveau() * n, true) + " de tokens";
            case "explosion" -> blocsExplosion(a, n) + " bloc" + (blocsExplosion(a, n) > 1 ? "s" : "")
                    + " au hasard (rayon " + Math.round(a.tailleAu(n)) + ")";
            case "excavation" -> pourcent(a.chanceAu(n), true) + " de chance, trou de " + Math.round(a.tailleAu(n)) + " × "
                    + Math.round(a.tailleAu(n)) + " × " + Math.round(a.profondeurAu(n));
            case "loto" -> pourcent(a.chanceAu(n), true) + " de chance d'un bloc ×" + Math.round(a.gain());
            case "casseur-de-mine" -> "1 bloc sur " + PrisonReglages.nombre(Math.round(1 / Math.max(1e-9, a.chanceAu(n))));
            default -> a.chance().length > 0 ? pourcent(a.chanceAu(n), true) + " de chance" : "actif";
        };
    }

    /** Combien de blocs l'Explosion casse a ce niveau (meme calcul que PrisonRecolte). */
    private static int blocsExplosion(PrisonReglages.Amelioration a, int n) {
        int r = (int) Math.round(a.tailleAu(n)), pleine = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if ((dx != 0 || dy != 0 || dz != 0) && dx * dx + dy * dy + dz * dz <= r * r + r) {
                        pleine++;
                    }
                }
            }
        }
        return a.max() <= 1 || n >= a.max() ? pleine : (int) Math.round(1 + (pleine - 1) * (n - 1) / (double) (a.max() - 1));
    }

    private static String pourcent(double x, boolean pourcent) {
        if (!pourcent) {
            return String.format(Locale.FRANCE, "%.1f", x).replace(",0", "");
        }
        double v = x * 100;
        String s = v >= 1 ? String.format(Locale.FRANCE, "%.1f", v) : String.format(Locale.FRANCE, "%.3f", v);
        return s.replaceAll(",?0+$", "") + " %";
    }

    void ouvrir(Player p) {
        Menu menu = new Menu();
        menu.inv = Bukkit.createInventory(menu, 54, Component.text("Ta pioche"));
        remplir(p, menu);
        p.openInventory(menu.inv);
    }

    private void remplir(Player p, Menu menu) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        menu.inv.clear();
        menu.cases.clear();
        ItemStack info = new ItemStack(Material.WOODEN_PICKAXE);
        ItemMeta im = info.getItemMeta();
        im.displayName(t("Pioche du prisonnier", GOLD).decorate(TextDecoration.BOLD));
        im.lore(List.of(t("Tes tokens : ● " + PrisonReglages.nombre(f.tokens), PrisonTableau.TOKEN),
                t("Tu en gagnes en minant (un peu à chaque bloc).", GRAY),
                t("Clic : +1 niveau. Maj + clic : jusqu'à +10.", GRAY)));
        info.setItemMeta(im);
        menu.inv.setItem(CASE_INFO, info);
        int i = 0;
        for (PrisonReglages.Amelioration a : reglages.ameliorations.values()) {
            if (i >= CASES.length) {
                break;
            }
            int n = f.niveau(a.id()), max = a.maxAu(f.prestige);
            ItemStack it = new ItemStack(a.icone());
            ItemMeta meta = it.getItemMeta();
            meta.displayName(t(a.nom(), a.bientot() ? GRAY : GOLD).decorate(TextDecoration.BOLD));
            List<Component> lore = new ArrayList<>();
            lore.add(t(a.texte(), WHITE));
            lore.add(t("Niveau " + n + " / " + max + (a.parPrestige() > 0 ? "  (+" + a.parPrestige() + " par prestige)" : ""), GRAY));
            lore.add(t("Maintenant : " + effet(a, n), GRAY));
            if (a.bientot()) {
                lore.add(t("Bientôt !", GRAY));
            } else if (n >= max) {
                lore.add(t("Niveau maximum !", GREEN));
            } else {
                lore.add(t("Prochain : " + effet(a, n + 1), GREEN));
                long prix = a.prixNiveau(n);
                lore.add(t("Prix : ● " + PrisonReglages.nombre(prix) + " tokens", f.tokens >= prix ? PrisonTableau.TOKEN : RED));
            }
            meta.lore(lore);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
            it.setItemMeta(meta);
            if (n > 0) {
                it.setAmount(Math.min(64, n));
            }
            menu.inv.setItem(CASES[i], it);
            menu.cases.put(CASES[i], a.id());
            i++;
        }
        // le sac a dos
        ItemStack sac = new ItemStack(Material.BUNDLE);
        ItemMeta sm = sac.getItemMeta();
        sm.displayName(t("Sac à dos", GOLD).decorate(TextDecoration.BOLD));
        List<Component> lore = new ArrayList<>();
        lore.add(t("Quand ton inventaire est plein, les blocs vont dedans.", WHITE));
        lore.add(t("/vendre vide aussi ton sac.", GRAY));
        int niv = f.sac, maxSac = reglages.sacCapacite.size();
        lore.add(t(niv == 0 ? "Tu n'as pas encore de sac." : "Niveau " + niv + " / " + maxSac + " : "
                + PrisonReglages.nombre(reglages.sacCapacite.get(niv - 1)) + " blocs", GRAY));
        if (niv < maxSac && niv < reglages.sacPrix.size()) {
            long prix = reglages.sacPrix.get(niv);
            lore.add(t("Prochain : " + PrisonReglages.nombre(reglages.sacCapacite.get(niv)) + " blocs", GREEN));
            lore.add(t("Prix : ● " + PrisonReglages.nombre(prix) + " tokens", f.tokens >= prix ? PrisonTableau.TOKEN : RED));
        } else {
            lore.add(t("Niveau maximum !", GREEN));
        }
        sm.lore(lore);
        sm.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        sac.setItemMeta(sm);
        menu.inv.setItem(CASE_SAC, sac);
    }

    /** Achete jusqu'a fois niveaux. Rend le nombre de niveaux achetes. */
    private int acheter(Player p, String id, int fois) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        PrisonReglages.Amelioration a = reglages.ameliorations.get(id);
        if (a == null || a.bientot()) {
            return 0;
        }
        int faits = 0;
        while (faits < fois) {
            int n = f.niveau(id);
            if (n >= a.maxAu(f.prestige)) {
                break;
            }
            long prix = a.prixNiveau(n);
            if (f.tokens < prix) {
                break;
            }
            f.tokens -= prix;
            f.niveaux.put(id, n + 1);
            faits++;
        }
        if (faits > 0) {
            joueurs.change();
            ItemStack it = trouver(p);
            if (it != null) {
                mettreAJour(p, it);
            }
        }
        return faits;
    }

    private boolean acheterSac(Player p) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        int n = f.sac;
        if (n >= reglages.sacCapacite.size() || n >= reglages.sacPrix.size() || f.tokens < reglages.sacPrix.get(n)) {
            return false;
        }
        f.tokens -= reglages.sacPrix.get(n);
        f.sac = n + 1;
        joueurs.change();
        return true;
    }

    @EventHandler
    public void onMenu(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu menu)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) {
            return;
        }
        boolean ok;
        if (e.getSlot() == CASE_SAC) {
            ok = acheterSac(p);
        } else {
            String id = menu.cases.get(e.getSlot());
            if (id == null) {
                return;
            }
            ok = acheter(p, id, e.isShiftClick() ? 10 : 1) > 0;
        }
        if (ok) {
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.5f, 1.6f);
        } else {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            p.sendActionBar(t("Pas assez de tokens (ou niveau maximum).", RED));
        }
        remplir(p, menu);
    }

    @EventHandler
    public void onMenuGlisser(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }

    /** Maj + clic droit avec la pioche en main : le menu. */
    @EventHandler
    public void onClicDroit(PlayerInteractEvent e) {
        Action a = e.getAction();
        if ((a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK) && e.getHand() == EquipmentSlot.HAND
                && e.getPlayer().isSneaking() && estLaPioche(e.getItem())) {
            e.setCancelled(true);
            ouvrir(e.getPlayer());
        }
    }

    // ---------- donner / mettre a jour la pioche ----------
    @EventHandler
    public void onMonde(PlayerChangedWorldEvent e) {
        // apres Multiverse-Inventories (qui change l'inventaire) et le passage en survie
        Bukkit.getScheduler().runTaskLater(plugin, () -> verifier(e.getPlayer()), 10L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> verifier(e.getPlayer()), 40L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMode(PlayerGameModeChangeEvent e) {
        // un dev qui repasse en survie dans la Prison recoit sa pioche
        Bukkit.getScheduler().runTaskLater(plugin, () -> verifier(e.getPlayer()), 2L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onJeter(PlayerDropItemEvent e) {
        if (estLaPioche(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
        }
    }

    // ---------- la pioche reste dans l'inventaire du joueur, quoi qu'il arrive (Matheo, 01/12) ----------
    /** Un coffre, un four, un echange... est ouvert (pas seulement l'inventaire du joueur). */
    private static boolean conteneurOuvert(InventoryView v) {
        InventoryType type = v.getTopInventory().getType();
        return type != InventoryType.CRAFTING && type != InventoryType.CREATIVE;
    }

    @EventHandler(ignoreCancelled = true)
    public void onClic(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !conteneurOuvert(e.getView())
                || e.getInventory().getHolder() instanceof Menu) {
            return;
        }
        // tant qu'un coffre est ouvert, la pioche ne bouge pas du tout : clic, Maj+clic, touches 1 a 9, touche F
        ItemStack barre = e.getHotbarButton() >= 0 ? p.getInventory().getItem(e.getHotbarButton()) : null;
        if (estLaPioche(e.getCurrentItem()) || estLaPioche(e.getCursor()) || estLaPioche(barre)
                || (e.getClick() == ClickType.SWAP_OFFHAND && estLaPioche(p.getInventory().getItemInOffHand()))) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlisser(InventoryDragEvent e) {
        if (!estLaPioche(e.getOldCursor()) || !conteneurOuvert(e.getView())) {
            return;
        }
        int haut = e.getView().getTopInventory().getSize();
        for (int slot : e.getRawSlots()) {
            if (slot < haut) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCadre(PlayerInteractEntityEvent e) {
        // ni dans un cadre, ni sur un support d'armure
        if ((e.getRightClicked() instanceof ItemFrame || e.getRightClicked() instanceof ArmorStand)
                && estLaPioche(e.getPlayer().getInventory().getItem(e.getHand()))) {
            e.setCancelled(true);
        }
    }

    /** Apres une remise a zero : l'ancienne pioche (avec ses enchantements) est reprise, une neuve est donnee. */
    void reprendre(Player p) {
        ItemStack[] contenu = p.getInventory().getContents();
        for (int i = 0; i < contenu.length; i++) {
            if (estLaPioche(contenu[i])) {
                p.getInventory().setItem(i, null);
            }
        }
        if (estLaPioche(p.getItemOnCursor())) {
            p.setItemOnCursor(null);
        }
        p.removePotionEffect(PotionEffectType.HASTE);
        p.removePotionEffect(PotionEffectType.NIGHT_VISION);
        verifier(p);
    }

    /** Pour le staff : fixe un niveau (tests). */
    boolean fixer(Player p, String id, int niveau) {
        if (!reglages.ameliorations.containsKey(id)) {
            return false;
        }
        joueurs.de(p.getUniqueId()).niveaux.put(id, Math.max(0, niveau));
        joueurs.change();
        ItemStack it = trouver(p);
        if (it != null) {
            mettreAJour(p, it);
        }
        return true;
    }
}
