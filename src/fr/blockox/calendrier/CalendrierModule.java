package fr.blockox.calendrier;

import fr.blockox.gems.GemsModule;
import fr.blockox.hub.PoliceJeu;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** LE CALENDRIER DE L'AVENT (03/12 ; l'idee vient de SkySword, vue par Meox) : /calendrier ouvre un menu (coffre de 4
 * rangees) dont le titre dessine tout le fond (Blockoxia_Pack/calendrier_pack.py : bois, ruban sous la neige, guirlandes,
 * 24 cases). Chaque jour de decembre, une case s'ouvre : des GEMMES (la monnaie de la boutique : du cosmetique seulement).
 * Gagne en jouant, jamais achete (regles de Mojang : pas de "caisse" payante). Un jour rate s'ouvre encore jusqu'a la fin
 * du mois (rattrapage). Les cases : coffre de fer (a venir), coffre d'or qui brille (a ouvrir), coche verte (ouverte) ; le
 * numero du jour est le nombre de l'objet. Les montants : calendrier.yml. LES CODES SONT AUSSI DANS LE PACK. */
public final class CalendrierModule implements Listener, CommandExecutor {
    private static final Key FONT = Key.key("blockoxia", "calendrier");
    private static final char BACKGROUND = '';
    private static final int OX = -18, CHUNK = 106;
    /** Les cases des jours (colonne, rangee) : 7 + 7 + 7, puis 3 au milieu (comme le dessin du pack). */
    private static final int[][] DAY_SLOTS = new int[24][];
    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final TextColor GOLD = TextColor.color(0xFFD640), GRAY = TextColor.color(0xAAAAB8),
            RED = TextColor.color(0xFF5A5A), GREEN = TextColor.color(0x7CF08F);

    static {
        for (int i = 0; i < 21; i++) {
            DAY_SLOTS[i] = new int[]{1 + i % 7, i / 7};
        }
        DAY_SLOTS[21] = new int[]{3, 3};
        DAY_SLOTS[22] = new int[]{4, 3};
        DAY_SLOTS[23] = new int[]{5, 3};
    }

    private static final class CalHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final JavaPlugin plugin;
    private final GemsModule gems;
    private final File file;
    private final Map<Integer, Integer> rewards = new HashMap<>();
    private boolean catchUp = true;
    private NamespacedKey key;

    public CalendrierModule(JavaPlugin plugin, GemsModule gems) {
        this.plugin = plugin;
        this.gems = gems;
        this.file = new File(plugin.getDataFolder(), "calendrier.yml");
    }

    public void enable() {
        load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        if (plugin.getCommand("calendrier") != null) {
            plugin.getCommand("calendrier").setExecutor(this);
        }
    }

    private void load() {
        if (!file.exists()) {
            try {
                file.getParentFile().mkdirs();
                Files.writeString(file.toPath(), DEFAULT_YML, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().warning("calendrier.yml : " + e.getMessage());
            }
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        catchUp = yml.getBoolean("rattrapage", true);
        rewards.clear();
        int base = yml.getInt("gemmes-par-jour", 15);
        for (int d = 1; d <= 24; d++) {
            rewards.put(d, yml.getInt("jours-speciaux." + d, base));
        }
        // une marque par annee : le calendrier de l'an prochain repart de zero
        key = new NamespacedKey(plugin, "calendrier_" + LocalDate.now(PARIS).getYear());
    }

    private static LocalDate today() {
        return LocalDate.now(PARIS);
    }

    /** Le jour de decembre (1 a 31), ou 0 si on n'est pas en decembre. */
    private static int december() {
        LocalDate d = today();
        return d.getMonthValue() == 12 ? d.getDayOfMonth() : 0;
    }

    private int opened(Player p) {
        Integer v = p.getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    private boolean isOpen(Player p, int day) {
        return (opened(p) & (1 << day)) != 0;
    }

    private boolean canOpen(Player p, int day) {
        int now = december();
        if (now == 0 || day > now || isOpen(p, day)) {
            return false;
        }
        return day == now || catchUp;
    }

    // ---------- le menu ----------

    private Component title() {
        String s = PoliceJeu.space(OX) + BACKGROUND + PoliceJeu.space(-1) + (char) (BACKGROUND + 1);
        return Component.text(s).font(FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none());
    }

    private ItemStack dayItem(Player p, int day) {
        boolean open = isOpen(p, day);
        boolean ready = canOpen(p, day);
        ItemStack it;
        ItemMeta m;
        List<Component> lore = new ArrayList<>();
        if (open) {
            it = new ItemStack(Material.LIME_DYE, day);
            m = it.getItemMeta();
            m.itemName(Component.text("Jour " + day + " : ouvert ✔", GREEN));
            lore.add(line("Tu as eu " + rewards.get(day) + " gemmes.", GRAY));
        } else if (ready) {
            it = new ItemStack(Material.PAPER, day);
            m = it.getItemMeta();
            m.setItemModel(NamespacedKey.fromString("blockoxia:coffre_legendaire"));
            m.setEnchantmentGlintOverride(true);
            m.itemName(Component.text("Jour " + day + " : à ouvrir !", GOLD).decorate(TextDecoration.BOLD));
            lore.add(line("Clique pour l'ouvrir : " + rewards.get(day) + " gemmes.", NamedTextColor.WHITE));
            if (day != december()) {
                lore.add(line("Tu l'avais raté : il t'attend encore.", GRAY));
            }
        } else {
            it = new ItemStack(Material.PAPER, day);
            m = it.getItemMeta();
            m.setItemModel(NamespacedKey.fromString("blockoxia:coffre_commun"));
            m.itemName(Component.text("Jour " + day, GRAY));
            lore.add(line(december() == 0 ? "Le calendrier revient en décembre." : "Reviens le " + day + " décembre !", GRAY));
        }
        m.lore(lore);
        it.setItemMeta(m);
        return it;
    }

    private static Component line(String s, Object color) {
        Component c = color instanceof TextColor tc ? Component.text(s, tc) : Component.text(s, (NamedTextColor) color);
        return c.decoration(TextDecoration.ITALIC, false);
    }

    private static int slot(int day) {
        int[] cr = DAY_SLOTS[day - 1];
        return cr[1] * 9 + cr[0];
    }

    public void open(Player p) {
        CalHolder h = new CalHolder();
        h.inventory = Bukkit.createInventory(h, 36, title());
        for (int d = 1; d <= 24; d++) {
            h.inventory.setItem(slot(d), dayItem(p, d));
        }
        p.openInventory(h.inventory);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.4f);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof CalHolder h) || !(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        e.setCancelled(true);
        if (e.getClickedInventory() != h.inventory) {
            return;
        }
        for (int d = 1; d <= 24; d++) {
            if (slot(d) != e.getRawSlot()) {
                continue;
            }
            if (!canOpen(p, d)) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
                if (!isOpen(p, d)) {
                    p.sendActionBar(Component.text(december() == 0 ? "Le calendrier revient en décembre !"
                            : "Patience : ce jour s'ouvre le " + d + " décembre.", RED));
                }
                return;
            }
            p.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, opened(p) | (1 << d));
            int n = rewards.get(d);
            gems.change(p, n, "calendrier de l'Avent, jour " + d);
            h.inventory.setItem(slot(d), dayItem(p, d));
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.3f);
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
            p.sendMessage(Component.text("❄ Jour " + d + " du calendrier : ", GOLD)
                    .append(Component.text("+" + n + " gemmes !", NamedTextColor.WHITE)));
            return;
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof CalHolder) {
            e.setCancelled(true);
        }
    }

    /** A l'arrivee, en decembre : si la case du jour n'est pas ouverte, un petit rappel cliquable. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int d = december();
            if (!p.isOnline() || d == 0 || d > 24 || isOpen(p, d)) {
                return;
            }
            p.sendMessage(Component.text("❄ Calendrier de l'Avent : ", GOLD)
                    .append(Component.text("la case du jour " + d + " t'attend ! ", NamedTextColor.WHITE))
                    .append(Component.text("[Ouvrir]", GREEN).decorate(TextDecoration.BOLD)
                            .clickEvent(ClickEvent.runCommand("/calendrier"))));
        }, 120L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("recharger") && sender.hasPermission("blockoxia.dev.deco")) {
            load();
            sender.sendMessage(Component.text("Calendrier rechargé.", NamedTextColor.GREEN));
            return true;
        }
        if (sender instanceof Player p) {
            open(p);
        } else {
            sender.sendMessage("Calendrier : aujourd'hui = jour " + december() + " de décembre ; jour 24 = "
                    + rewards.get(24) + " gemmes ; rattrapage " + catchUp + ".");
        }
        return true;
    }

    private static final String DEFAULT_YML = """
            # LE CALENDRIER DE L'AVENT (/calendrier) : une case par jour, du 1er au 24 decembre (heure de Paris).
            # Gagne en jouant, jamais achete : ce sont des gemmes (elles n'achetent que du cosmetique).
            # gemmes-par-jour : le montant d'une case ordinaire ; jours-speciaux : les cases plus grosses.
            # rattrapage : true = un jour rate s'ouvre encore jusqu'a la fin du mois ; false = seulement le jour meme.
            # Apres un changement : /calendrier recharger.
            gemmes-par-jour: 15
            jours-speciaux:
              6: 40      # la Saint-Nicolas
              13: 40
              20: 40
              24: 150    # le grand jour
            rattrapage: true
            """;
}
