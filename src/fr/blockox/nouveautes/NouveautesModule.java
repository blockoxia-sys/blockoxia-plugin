package fr.blockox.nouveautes;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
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
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** LE PANNEAU DES NOUVEAUTES (Meox, 03/12 : "quand le joueur spawn, un panel custom qui dit les update du jeu, avec un
 * bouton D'ACCORD ! orange jaune or" ; maquette A, puis un panneau de BOIS en relief et un bouton LISSE comme JOUER du
 * launcher ; puis "mets le panel au MILIEU et le bouton juste en dessous").
 * Un MENU (coffre de 3 rangees) : le jeu le centre sur tous les ecrans, la ou une fenetre de dialogue reste collee en
 * haut. Son TITRE dessine tout (le pack : Blockoxia_Pack/nouveautes_pack.py) : le panneau de bois, le bouton or, et le
 * vrai texte de nouveautes.yml, chaque ligne dans sa police (descendue pile sur sa plaque). Un clic n'importe ou, ou
 * Echap, ferme. Au hub, l'inventaire du joueur (les objets du hub) est mis de cote le temps du menu : le jeu dessine
 * les objets PAR-DESSUS le titre. Il s'ouvre a l'arrivee, une fois par version (nouveautes.yml : changer "version" le
 * remontre a tous) ; /nouveautes le rouvre. LES CODES ET LES MESURES SONT DES DEUX COTES (plugin et pack). */
public final class NouveautesModule implements Listener, CommandExecutor {
    private static final Key FONT = Key.key("blockoxia", "nouveautes");
    private static final char PANEL = '', BUTTON = '', ICONS = '';
    private static final char SPACE_NEG = '', SPACE_POS = '';
    private static final List<String> ICON_NAMES = List.of("pioche", "epee", "panneau", "plume", "emeraude", "etoile",
            "carte", "diamant", "livre", "pinceau", "pousse", "cle", "gateau", "cloche", "lingot", "fusee", "etiquette",
            "totem", "boussole", "horloge", "xp", "pomme", "sac", "papier");
    private static final int MAX = 4;
    /** Les mesures du pack : le panneau (400 de large) commence 120 a gauche du titre ; le texte des plaques fait 290 de
     * large (icone 17 + 6, puis le texte) ; le bouton (180 avec sa lueur) est centre sur le panneau. */
    private static final int OX = -120, PANEL_W = 400, PANEL_CHUNK = 200, TEXT_W = 290, ICON_ADVANCE = 17, ICON_GAP = 6;
    private static final int BUTTON_IMG_W = 180, BUTTON_CHUNKS = 3, BUTTON_CHUNK = 60;
    private static final String WORLD_HUB = "hub";
    private static final TextColor TITLE = TextColor.color(0xFFD640), TEXT = TextColor.color(0xE1E1E8),
            DATE = TextColor.color(0xE2CEA0);
    /** La largeur des lettres de la police du jeu (lue dans le client 26.3 ; 6 pour toutes les autres, 4 pour l'espace). */
    private static final Map<Character, Integer> WIDTHS = new HashMap<>();

    static {
        String[] groups = {"2!',.:;i|", "3`l’", "4\"()*I[]t{}îïÎ", "5<>fk°",
                "7@~«»–", "8…", "9—", "10œŒ"};
        for (String g : groups) {
            int n = Character.isDigit(g.charAt(1)) ? 2 : 1;
            int w = Integer.parseInt(g.substring(0, n));
            for (char c : g.substring(n).toCharArray()) {
                WIDTHS.put(c, w);
            }
        }
        WIDTHS.put(' ', 4);
    }

    private record News(String icon, String title, String text) {
    }

    /** Le menu des nouveautes (on le reconnait a ce porteur) et l'inventaire mis de cote pendant qu'il est ouvert. */
    private static final class NewsHolder implements InventoryHolder {
        private Inventory inventory;
        private ItemStack[] saved;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final JavaPlugin plugin;
    private final NamespacedKey seenKey;
    private final File file;
    private String version = "";
    private String date = "";
    private final List<News> news = new ArrayList<>();
    private final Map<UUID, NewsHolder> open = new HashMap<>();

    public NouveautesModule(JavaPlugin plugin) {
        this.plugin = plugin;
        this.seenKey = new NamespacedKey(plugin, "nouveautes_vues");
        this.file = new File(plugin.getDataFolder(), "nouveautes.yml");
    }

    public void enable() {
        load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        if (plugin.getCommand("nouveautes") != null) {
            plugin.getCommand("nouveautes").setExecutor(this);
        }
    }

    private void load() {
        if (!file.exists()) {
            try {
                file.getParentFile().mkdirs();
                Files.writeString(file.toPath(), DEFAULT_YML, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().warning("nouveautes.yml : " + e.getMessage());
            }
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        version = yml.getString("version", "");
        date = yml.getString("date", "");
        news.clear();
        for (Map<?, ?> m : yml.getMapList("nouveautes")) {
            if (news.size() >= MAX) {
                plugin.getLogger().warning("nouveautes.yml : " + MAX + " nouveautes au plus, les autres sont ignorees");
                break;
            }
            news.add(new News(String.valueOf(m.get("icone")), String.valueOf(m.get("titre")),
                    m.get("texte") == null ? "" : String.valueOf(m.get("texte"))));
        }
    }

    // ---------- la police : largeurs, espaces, images ----------

    private static int width(String s) {
        int w = 0;
        for (char c : s.toCharArray()) {
            w += WIDTHS.getOrDefault(c, 6);
        }
        return w;
    }

    /** Coupe un texte trop long (avec "..." du jeu) pour qu'il tienne dans max pixels. */
    private static String fit(String s, int max) {
        if (width(s) <= max) {
            return s;
        }
        while (!s.isEmpty() && width(s) + 8 > max) {
            s = s.substring(0, s.length() - 1);
        }
        return s.stripTrailing() + "…";
    }

    /** Un deplacement de d pixels (negatif : vers la gauche), en espaces de la police (puissances de 2). */
    private static String space(int d) {
        StringBuilder out = new StringBuilder();
        int a = Math.abs(d);
        for (int k = 10; k >= 0; k--) {
            while (a >= (1 << k)) {
                out.append((char) ((d < 0 ? SPACE_NEG : SPACE_POS) + k));
                a -= 1 << k;
            }
        }
        return out.toString();
    }

    /** Le titre du menu, un "stylo" qui avance : on pose des images, des deplacements et des bouts de texte. */
    private static final class Pen {
        private final TextComponent.Builder out = Component.text();
        private int x;

        Pen moveTo(int target) {
            if (target != x) {
                out.append(Component.text(space(target - x)).font(FONT));
                x = target;
            }
            return this;
        }

        Pen image(int at, char c, int w) {
            moveTo(at);
            out.append(Component.text(String.valueOf(c)).font(FONT).color(NamedTextColor.WHITE)
                    .shadowColor(ShadowColor.none()));
            x += w + 1;
            return this;
        }

        /** Un texte dans la police de la ligne k (0 : la date ; 1 + 2i : le titre de la plaque i ; 2 + 2i : son texte). */
        Pen text(int at, int line, String s, TextColor color) {
            moveTo(at);
            out.append(Component.text(s).font(Key.key("blockoxia", "nouveautes_t" + line)).color(color)
                    .shadowColor(ShadowColor.none()));
            x += width(s);
            return this;
        }

        Pen icon(int at, int line, int index) {
            moveTo(at);
            out.append(Component.text(String.valueOf((char) (ICONS + index))).font(Key.key("blockoxia", "nouveautes_t" + line))
                    .color(NamedTextColor.WHITE).shadowColor(ShadowColor.none()));
            x += ICON_ADVANCE;
            return this;
        }

        Component build() {
            return out.build();
        }
    }

    // ---------- le menu ----------

    private Component title() {
        int n = Math.max(1, news.size());
        Pen pen = new Pen();
        // les images d'abord (leur largeur est sure), le texte ensuite
        pen.image(OX, (char) (PANEL + 2 * (n - 1)), PANEL_CHUNK).image(OX + PANEL_CHUNK, (char) (PANEL + 2 * (n - 1) + 1), PANEL_CHUNK);
        int bx = OX + PANEL_W / 2 - BUTTON_IMG_W / 2;
        for (int c = 0; c < BUTTON_CHUNKS; c++) {
            pen.image(bx + BUTTON_CHUNK * c, (char) (BUTTON + 3 * (n - 1) + c), BUTTON_CHUNK);
        }
        if (!date.isBlank()) {
            String d = fit(date, TEXT_W);
            pen.text(OX + PANEL_W / 2 - width(d) / 2, 0, d, DATE);
        }
        int tx = OX + PANEL_W / 2 - TEXT_W / 2;
        for (int i = 0; i < news.size(); i++) {
            News e = news.get(i);
            int ic = ICON_NAMES.indexOf(e.icon());
            if (ic >= 0) {
                pen.icon(tx, 1 + 2 * i, ic);
            }
            int at = tx + ICON_ADVANCE + ICON_GAP;
            pen.text(at, 1 + 2 * i, fit(e.title(), TEXT_W - ICON_ADVANCE - ICON_GAP), TITLE);
            pen.text(at, 2 + 2 * i, fit(e.text(), TEXT_W - ICON_ADVANCE - ICON_GAP), TEXT);
        }
        return pen.build();
    }

    public void open(Player p) {
        if (news.isEmpty()) {
            return;
        }
        NewsHolder holder = new NewsHolder();
        holder.inventory = Bukkit.createInventory(holder, 27, title());
        // au hub, l'inventaire ne contient que les objets du hub : on le met de cote le temps du menu (sinon ils se
        // dessinent par-dessus le panneau) ; ailleurs, on n'y touche pas
        if (p.getWorld().getName().equals(WORLD_HUB)) {
            holder.saved = p.getInventory().getStorageContents().clone();
            p.getInventory().setStorageContents(new ItemStack[holder.saved.length]);
        }
        open.put(p.getUniqueId(), holder);
        p.openInventory(holder.inventory);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.2f);
        p.getPersistentDataContainer().set(seenKey, PersistentDataType.STRING, version);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof NewsHolder)) {
            return;
        }
        e.setCancelled(true);
        if (e.getWhoClicked() instanceof Player p) {
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof NewsHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof NewsHolder holder) || !(e.getPlayer() instanceof Player p)) {
            return;
        }
        open.remove(p.getUniqueId());
        if (holder.saved != null) {
            p.getInventory().setStorageContents(holder.saved);
            holder.saved = null;
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (version.equals(p.getPersistentDataContainer().get(seenKey, PersistentDataType.STRING))) {
            return;
        }
        // 2 secondes : le joueur est pose au spawn et voit le hub avant que le panneau s'ouvre
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // (pas par-dessus un autre menu deja ouvert)
            if (p.isOnline() && p.getOpenInventory().getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) {
                open(p);
            }
        }, 40L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("recharger") && sender.hasPermission("blockoxia.dev.deco")) {
            load();
            sender.sendMessage(Component.text("Nouveautés rechargées : version " + version + ", " + news.size()
                    + " nouveautés.", NamedTextColor.GREEN));
            return true;
        }
        if (sender instanceof Player p) {
            open(p);
            if (news.isEmpty()) {
                p.sendMessage(Component.text("Pas de nouveautés pour l'instant.", NamedTextColor.GRAY));
            }
        } else {
            // depuis la console : on construit le titre pour verifier qu'il est valable (sans joueur pour le voir)
            Component t = title();
            sender.sendMessage("Menu des nouveautés OK : version " + version + ", " + news.size() + " nouveautés, titre de "
                    + net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(t).length()
                    + " caractères.");
        }
        return true;
    }

    private static final String DEFAULT_YML = """
            # LE PANNEAU DES NOUVEAUTES : il s'ouvre a l'arrivee, une fois par version. Changer "version" (par exemple
            # la date) le remontre a TOUS les joueurs. /nouveautes le rouvre ; /nouveautes recharger relit ce fichier.
            # 4 nouveautes au plus. "date" : la ligne sous le titre. Titre et texte : courts (une ligne chacun, sinon ils
            # sont coupes avec "...").
            # Icones : pioche, epee, panneau, plume, emeraude, etoile, carte, diamant, livre, pinceau, pousse, cle,
            #          gateau, cloche, lingot, fusee, etiquette, totem, boussole, horloge, xp, pomme, sac, papier
            version: "2026-12-03c"
            date: "Mise à jour du 3 décembre"
            nouveautes:
              - icone: pioche
                titre: "La Prison arrive bientôt !"
                texte: "Mine, gagne, monte de rang."
              - icone: panneau
                titre: "Des panneaux pour te guider"
                texte: "Suis-les pour choisir ton mode."
              - icone: plume
                titre: "Les îles du ciel"
                texte: "Un décor géant, à admirer du spawn."
              - icone: emeraude
                titre: "Ta récompense du jour"
                texte: "Tape /recompense chaque jour."
            """;
}
