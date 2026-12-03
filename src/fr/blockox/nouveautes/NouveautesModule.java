package fr.blockox.nouveautes;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** LE PANNEAU DES NOUVEAUTES (Meox, 03/12 : "quand le joueur spawn, un panel custom qui dit les update du jeu, avec un
 * bouton D'ACCORD ! orange jaune or" ; maquette A choisie, puis un panneau de BOIS en relief et un bouton LISSE
 * comme JOUER du launcher). Une vraie fenetre du jeu (Dialog) que le pack habille : bande d'or en haut et en bas de
 * l'ecran, chaines, ruban rouge NOUVEAUTES, panneau de bois, plaques gravees, bouton or lisse. Elle s'ouvre a l'arrivee,
 * UNE fois par version (nouveautes.yml : changer "version" la remontre a tout le monde) ; /nouveautes la rouvre.
 * Le texte vient de nouveautes.yml (pas besoin de refaire le pack pour changer une nouveaute) ; les images et leurs
 * positions viennent du pack (Blockoxia_Pack/nouveautes_pack.py) : LES CODES ET LES MESURES SONT DES DEUX COTES. */
public final class NouveautesModule implements Listener, CommandExecutor {
    private static final Key FONT = Key.key("blockoxia", "nouveautes");
    private static final char PANEL = '', BAND_TOP = '', BAND_BOTTOM = '', BUTTON_OK = '';
    private static final char ICONS = '', SPACE_NEG = '', SPACE_POS = '';
    private static final List<String> ICON_NAMES = List.of("pioche", "epee", "panneau", "plume", "emeraude", "etoile",
            "carte", "diamant", "livre", "pinceau", "pousse", "cle", "gateau", "cloche", "lingot", "fusee", "etiquette",
            "totem", "boussole", "horloge", "xp", "pomme", "sac", "papier");
    /** Au plus 4 nouveautes : au-dela, le corps de la fenetre ne tient plus a sa place (y 63) et le cadre se decale. */
    private static final int MAX = 4;
    /** Chaque ligne est completee a 290 pixels : le jeu centre chaque ligne, donc des lignes egales gardent les icones
     * en colonne (dans leurs cases, dessinees par le pack). Une icone + son ecart = 23 pixels. */
    private static final int TEXT_W = 290, ICON_ADVANCE = 17, ICON_GAP = 6;
    private static final int PANEL_W = 400, PANEL_CHUNK = 200, BAND_W = 240, BAND_CHUNKS = 8, BUTTON_W = 170;
    private static final int BUTTON_IMG_W = 180, BUTTON_CHUNKS = 3;
    /** La largeur "mesuree" du titre : le petit bouton "!" du jeu (rendu invisible par le pack) tombe a droite du ruban. */
    private static final int TITLE_W = 410;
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

    private final JavaPlugin plugin;
    private final NamespacedKey seenKey;
    private final File file;
    private String version = "";
    private String date = "";
    private final List<News> news = new ArrayList<>();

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

    private static Component glyphs(String s) {
        return Component.text(s).font(FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none());
    }

    /** Une ligne d'images : on y pose des images a des x choisis (le "stylo" avance de la largeur + 1 a chaque image). */
    private static final class Pen {
        private final StringBuilder out = new StringBuilder();
        private int x;

        Pen moveTo(int target) {
            out.append(space(target - x));
            x = target;
            return this;
        }

        Pen image(int at, char c, int w) {
            moveTo(at);
            out.append(c);
            x += w + 1;
            return this;
        }

        Component build() {
            return glyphs(out.toString());
        }
    }

    // ---------- la fenetre ----------

    private Dialog build() {
        int n = Math.max(1, news.size());
        // le titre : le jeu l'ecrit a partir de (centre - (TITLE_W + 30) / 2) ; o = le centre de l'ecran pour le stylo
        int o = (TITLE_W + 30) / 2;
        Pen title = new Pen();
        for (int i = 0; i < BAND_CHUNKS; i++) {
            title.image(o - BAND_W * BAND_CHUNKS / 2 + BAND_W * i, BAND_TOP, BAND_W);
        }
        title.image(o - PANEL_W / 2, (char) (PANEL + 2 * (n - 1)), PANEL_CHUNK)
                .image(o - PANEL_W / 2 + PANEL_CHUNK, (char) (PANEL + 2 * (n - 1) + 1), PANEL_CHUNK)
                .moveTo(TITLE_W);
        // le corps : la date (centree), une ligne vide, puis 2 lignes par nouveaute (icone + titre, puis le texte) et une
        // ligne vide entre deux : les cartes du pack sont dessinees a ces lignes-la
        TextComponent.Builder body = Component.text();
        body.append(date.isBlank() ? glyphs(space(1)) : Component.text(fit(date, TEXT_W), DATE))
                .append(Component.newline()).append(glyphs(space(1))).append(Component.newline());
        for (int i = 0; i < news.size(); i++) {
            News e = news.get(i);
            if (i > 0) {
                body.append(Component.newline()).append(glyphs(space(1))).append(Component.newline());
            }
            int ic = ICON_NAMES.indexOf(e.icon());
            String t = fit(e.title(), TEXT_W - ICON_ADVANCE - ICON_GAP);
            String s = fit(e.text(), TEXT_W - ICON_ADVANCE - ICON_GAP);
            body.append(glyphs((ic >= 0 ? String.valueOf((char) (ICONS + ic)) : space(ICON_ADVANCE)) + space(ICON_GAP)))
                    .append(Component.text(t, TITLE))
                    .append(glyphs(space(TEXT_W - ICON_ADVANCE - ICON_GAP - width(t))))
                    .append(Component.newline())
                    .append(glyphs(space(ICON_ADVANCE + ICON_GAP)))
                    .append(Component.text(s, TEXT))
                    .append(glyphs(space(TEXT_W - ICON_ADVANCE - ICON_GAP - width(s))));
        }
        // le bouton : un texte de largeur 0, centre sur le bouton ; il pose la bande du bas puis le bouton or
        Pen button = new Pen();
        for (int i = 0; i < BAND_CHUNKS; i++) {
            button.image(-BAND_W * BAND_CHUNKS / 2 + BAND_W * i, BAND_BOTTOM, BAND_W);
        }
        // le bouton lisse (comme JOUER du launcher) : 180 de large avec sa lueur, en 3 morceaux de 60
        for (int i = 0; i < BUTTON_CHUNKS; i++) {
            button.image(-BUTTON_IMG_W / 2 + 60 * i, (char) (BUTTON_OK + i), 60);
        }
        button.moveTo(0);
        DialogBase base = DialogBase.builder(title.build())
                .externalTitle(Component.text("Nouveautés"))
                .canCloseWithEscape(true)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(List.of(DialogBody.plainMessage(body.build(), TEXT_W + 20)))
                .build();
        return Dialog.create(b -> b.empty().base(base)
                .type(DialogType.notice(ActionButton.builder(button.build()).width(BUTTON_W).build())));
    }

    public void open(Player p) {
        if (news.isEmpty()) {
            return;
        }
        p.showDialog(build());
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.2f);
        p.getPersistentDataContainer().set(seenKey, PersistentDataType.STRING, version);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (version.equals(p.getPersistentDataContainer().get(seenKey, PersistentDataType.STRING))) {
            return;
        }
        // 2 secondes : le joueur est pose au spawn et voit le hub avant que la fenetre s'ouvre
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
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
            // depuis la console : on construit la fenetre pour verifier qu'elle est valable (sans joueur pour la voir)
            build();
            sender.sendMessage("Fenêtre des nouveautés OK : version " + version + ", " + news.size() + " nouveautés.");
        }
        return true;
    }

    private static final String DEFAULT_YML = """
            # LE PANNEAU DES NOUVEAUTES : il s'ouvre a l'arrivee, une fois par version. Changer "version" (par exemple
            # la date) le remontre a TOUS les joueurs. /nouveautes le rouvre ; /nouveautes recharger relit ce fichier.
            # 4 nouveautes au plus. "date" : la ligne grise sous le titre. Titre et texte : courts (une ligne chacun, sinon ils sont coupes avec "...").
            # Icones : pioche, epee, panneau, plume, emeraude, etoile, carte, diamant, livre, pinceau, pousse, cle,
            #          gateau, cloche, lingot, fusee, etiquette, totem, boussole, horloge, xp, pomme, sac, papier
            version: "2026-12-03b"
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
