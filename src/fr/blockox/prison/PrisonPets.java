package fr.blockox.prison;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** ETAPE 7 : LES PETS (decisions n10 et n17).
 * - Un pet donne un bonus (dollars, xp, tokens, essence ou lootbox) selon sa rarete et son niveau. Un seul a la fois (/pets).
 * - Il flotte a cote du joueur (un petit objet qui tourne), visible par tous, seulement dans la Prison.
 * - On le monte de niveau avec l'ESSENCE (gagnee en minant). Il se GAGNE en jouant (lootbox de pets) : jamais achete. */
final class PrisonPets implements Listener {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xFF6A6A;
    private static final int MAX_PETS = 45, CASE_INFO = 49;

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final Map<UUID, ItemDisplay> suiveurs = new HashMap<>();
    private int tick;

    PrisonPets(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs) {
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::suivre, 40L, 2L);
    }

    void disable() {
        suiveurs.values().forEach(d -> {
            if (d.isValid()) {
                d.remove();
            }
        });
        suiveurs.clear();
    }

    private static Component t(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    private static String pct(double v) {
        String s = String.format(Locale.FRANCE, "%.1f", v);
        return (s.endsWith(",0") ? s.substring(0, s.length() - 2) : s) + " %";
    }

    private String nomBonus(String b) {
        return switch (b) {
            case "dollars" -> "d'argent";
            case "xp" -> "d'XP";
            case "tokens" -> "de tokens";
            case "essence" -> "d'essence";
            case "lootbox" -> "de lootbox";
            default -> b;
        };
    }

    /** Le bonus de ce pet, en % (« +4,5 % de tokens »). */
    private double bonus(PrisonJoueurs.Pet p) {
        PrisonReglages.RaretePet r = reglages.raretesPet.get(p.rarete);
        return r == null ? 0 : r.bonus() + r.parNiveau() * (p.niveau - 1);
    }

    /** Le prix en essence pour passer du niveau n au suivant. */
    private long prixNiveau(int n) {
        return Math.max(1, Math.round(reglages.petPrix * Math.pow(reglages.petMultiplicateur, n - 1)));
    }

    /** « Pet rare » (pour les lots de lootbox). */
    String nomRarete(String rarete) {
        PrisonReglages.RaretePet r = reglages.raretesPet.get(rarete);
        return "Pet " + (r == null ? rarete : r.nom());
    }

    /** Donne un pet de cette rarete (sorte au hasard). */
    void donner(Player p, String rarete) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        List<String> sortes = new ArrayList<>(reglages.sortesPet.keySet());
        PrisonReglages.RaretePet r = reglages.raretesPet.get(rarete);
        if (sortes.isEmpty() || r == null) {
            return;
        }
        if (f.pets.size() >= MAX_PETS) {
            // plus de place : on rend de l'essence a la place (rien n'est perdu)
            long essence = prixNiveau(1);
            f.essence += essence;
            p.sendMessage(t("Tu as déjà " + MAX_PETS + " pets : tu reçois " + essence + " essence à la place.", GRAY));
            joueurs.change();
            return;
        }
        String sorte = sortes.get(ThreadLocalRandom.current().nextInt(sortes.size()));
        PrisonJoueurs.Pet pet = new PrisonJoueurs.Pet(sorte, rarete, 1);
        f.pets.add(pet);
        if (f.petActif < 0) {
            f.petActif = f.pets.size() - 1;
        }
        joueurs.change();
        PrisonReglages.SortePet s = reglages.sortesPet.get(sorte);
        p.sendMessage(t("Nouveau pet : " + s.nom() + " (" + r.nom() + ") : +" + pct(bonus(pet)) + " " + nomBonus(s.bonus())
                + " ! (/pets)", r.couleur()));
        p.playSound(p.getLocation(), Sound.ENTITY_CAT_AMBIENT, 1f, 1.4f);
    }

    // ---------- le menu /pets ----------
    private static final class Menu implements InventoryHolder {
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    void ouvrir(Player p) {
        Menu menu = new Menu();
        menu.inv = Bukkit.createInventory(menu, 54, Component.text("Tes pets"));
        remplir(p, menu);
        p.openInventory(menu.inv);
    }

    private void remplir(Player p, Menu menu) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        menu.inv.clear();
        for (int i = 0; i < f.pets.size() && i < MAX_PETS; i++) {
            PrisonJoueurs.Pet pet = f.pets.get(i);
            PrisonReglages.SortePet s = reglages.sortesPet.get(pet.sorte);
            PrisonReglages.RaretePet r = reglages.raretesPet.get(pet.rarete);
            if (s == null || r == null) {
                continue;
            }
            boolean actif = i == f.petActif;
            ItemStack it = new ItemStack(s.objet());
            ItemMeta m = it.getItemMeta();
            m.displayName(t(s.nom() + (actif ? "  ✔ avec toi" : ""), r.couleur()).decorate(TextDecoration.BOLD));
            List<Component> lore = new ArrayList<>();
            lore.add(t("Rareté : " + r.nom() + " · niveau " + pet.niveau + " / " + reglages.petNiveauMax, WHITE));
            lore.add(t("Bonus : +" + pct(bonus(pet)) + " " + nomBonus(s.bonus()), GREEN));
            lore.add(Component.empty());
            lore.add(t(actif ? "Clic : le ranger" : "Clic : le prendre avec toi", GOLD));
            if (pet.niveau < reglages.petNiveauMax) {
                long prix = prixNiveau(pet.niveau);
                lore.add(t("Maj + clic : niveau " + (pet.niveau + 1) + " (+" + pct(r.parNiveau()) + ") pour ✦ "
                        + PrisonReglages.nombre(prix) + " essence", f.essence >= prix ? PrisonTableau.ESSENCE : RED));
            } else {
                lore.add(t("Niveau maximum !", GREEN));
            }
            m.lore(lore);
            if (actif) {
                m.setEnchantmentGlintOverride(true);
            }
            m.addItemFlags(ItemFlag.values());
            it.setItemMeta(m);
            menu.inv.setItem(i, it);
        }
        ItemStack info = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta im = info.getItemMeta();
        im.displayName(t("Ton essence : ✦ " + PrisonReglages.nombre(f.essence), PrisonTableau.ESSENCE).decorate(TextDecoration.BOLD));
        im.lore(List.of(t("Un seul pet te suit à la fois : c'est son bonus qui compte.", GRAY),
                t("Les pets se trouvent dans les lootbox de pets (en minant).", GRAY),
                t("L'essence sert à les faire monter de niveau.", GRAY)));
        info.setItemMeta(im);
        menu.inv.setItem(CASE_INFO, info);
    }

    @EventHandler
    public void onClic(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu menu)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) {
            return;
        }
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        int i = e.getSlot();
        if (i < 0 || i >= f.pets.size() || i >= MAX_PETS) {
            return;
        }
        PrisonJoueurs.Pet pet = f.pets.get(i);
        if (e.isShiftClick()) {
            long prix = prixNiveau(pet.niveau);
            if (pet.niveau >= reglages.petNiveauMax || f.essence < prix) {
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
                p.sendActionBar(t("Pas assez d'essence (ou niveau maximum).", RED));
            } else {
                f.essence -= prix;
                pet.niveau++;
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
            }
        } else {
            f.petActif = f.petActif == i ? -1 : i;
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
        }
        joueurs.change();
        remplir(p, menu);
    }

    @EventHandler
    public void onGlisser(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }

    // ---------- le pet qui suit ----------
    /** Toutes les 2 ticks : le pet actif flotte a cote de l'epaule droite de son joueur, en tournant doucement. */
    private void suivre() {
        tick++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            PrisonJoueurs.Fiche f = joueurs.de(id);
            PrisonJoueurs.Pet pet = f.petActif();
            PrisonReglages.SortePet s = pet == null ? null : reglages.sortesPet.get(pet.sorte);
            ItemDisplay d = suiveurs.get(id);
            if (s == null || !p.getWorld().getName().equals(reglages.monde) || p.isDead()) {
                if (d != null) {
                    d.remove();
                    suiveurs.remove(id);
                }
                continue;
            }
            // a droite du joueur, un peu en arriere, qui monte et descend
            Vector droite = p.getLocation().getDirection().setY(0).normalize().crossProduct(new Vector(0, 1, 0));
            Location l = p.getLocation().add(droite.multiply(0.8)).add(0, 1.6 + Math.sin(tick / 8.0) * 0.12, 0);
            l.setYaw((tick * 6) % 360);
            l.setPitch(0);
            if (d == null || !d.isValid() || !d.getWorld().equals(p.getWorld()) || d.getLocation().distanceSquared(l) > 64) {
                if (d != null) {
                    d.remove();
                }
                d = p.getWorld().spawn(l, ItemDisplay.class, it -> {
                    it.setPersistent(false);
                    it.setTeleportDuration(2);
                    it.setBillboard(Display.Billboard.FIXED);
                    it.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.45f, 0.45f, 0.45f),
                            new AxisAngle4f()));
                });
                suiveurs.put(id, d);
            }
            if (d.getItemStack().getType() != s.objet()) {
                d.setItemStack(new ItemStack(s.objet()));
            }
            d.teleport(l);
        }
    }

    @EventHandler
    public void onPart(PlayerQuitEvent e) {
        ItemDisplay d = suiveurs.remove(e.getPlayer().getUniqueId());
        if (d != null) {
            d.remove();
        }
    }
}
