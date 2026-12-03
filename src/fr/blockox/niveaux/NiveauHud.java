package fr.blockox.niveaux;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** LA BARRE DE NIVEAU DU HUB (Meox, 01/12 : "toujours pas de LVL bar UI" : en creatif, le jeu cache sa barre d'XP).
 * Notre propre barre, dessinee par le pack (polices blockoxia:hud et blockoxia:hud_texte, voir hud_files dans
 * Blockoxia_Pack/construire_pack.py) et envoyee dans le texte d'action : elle se voit dans TOUS les modes de jeu,
 * pile a la place de la barre d'XP. Verte en 3D, un reflet la balaie ; "LV.12" dans notre police pixel, blanc avec un
 * relief vert, au MILIEU de la barre coupee en deux (comme Paladium) : il ne touche ni les coeurs ni la nourriture.
 * 3 styles, les maquettes choisies par Meox : D (par defaut : lime, plus fine), F, E (le vide transparent) ; chacun
 * change le sien : /niveau barre F|E|D.
 * Un autre message d'action (une quete, un decor pose...) passe d'abord : pause(joueur, duree) laisse la place.
 * LES CODES SONT AUSSI DANS LE PACK (HUD_STYLES, HUD_GAPS, hud_bar_code...) : les changer des deux cotes. */
public final class NiveauHud {
    private static final Key BAR_FONT = Key.key("blockoxia", "hud");
    private static final Key TEXT_FONT = Key.key("blockoxia", "hud_texte");
    private static final int LEVELS = 37, FRAMES = 8;
    private static final int BAR_ADVANCE = 183;            // 182 pixels + 1 d'espace (police bitmap)
    private static final int LV_ADVANCE = 15, DIGIT_ADVANCE = 6;   // "LV." 14 px, un chiffre 5 px (+ 1 d'espace)
    public static final String STYLES = "FED";            // l'ordre des codes du pack
    private static final int DEFAULT_STYLE = 2;           // D, le style choisi par Meox (01/12)
    private static final Map<UUID, Long> PAUSED = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> STYLE = new ConcurrentHashMap<>();

    private final JavaPlugin plugin;
    private final NiveauxModule niveaux;
    private int tick;

    NiveauHud(JavaPlugin plugin, NiveauxModule niveaux) {
        this.plugin = plugin;
        this.niveaux = niveaux;
    }

    /** Laisse la place a un autre message d'action pendant "millis" (sinon la barre l'effacerait aussitot). */
    public static void pause(Player p, long millis) {
        PAUSED.put(p.getUniqueId(), System.currentTimeMillis() + millis);
    }

    /** Le style de barre de ce joueur : "F", "E" ou "D". Rend false si la lettre n'existe pas. */
    static boolean setStyle(Player p, String letter) {
        int i = STYLES.indexOf(letter.toUpperCase());
        if (letter.length() != 1 || i < 0) {
            return false;
        }
        STYLE.put(p.getUniqueId(), i);
        return true;
    }

    void enable() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 40L, 3L);
    }

    private void refresh() {
        tick++;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean survie = SurvieHud.applies(p);                  // en Survie : la barre d'XP bleue + la notre
            if (!survie && !niveaux.showsBar(p)) {
                continue;
            }
            Long until = PAUSED.get(p.getUniqueId());
            if (until != null) {
                if (until > now) {
                    continue;
                }
                PAUSED.remove(p.getUniqueId());
            }
            long[] l = niveaux.progress(p.getUniqueId());
            if (survie) {
                p.sendActionBar(SurvieHud.bar(p.getLevel(), p.getExp(), (int) l[0], (double) l[1] / Math.max(1, l[2]),
                        tick));
                continue;
            }
            int style = STYLE.getOrDefault(p.getUniqueId(), DEFAULT_STYLE);
            p.sendActionBar(bar((int) l[0], (double) l[1] / Math.max(1, l[2]), tick, style));
        }
    }

    /** Un decalage horizontal de "px" pixels (negatif : a gauche), avec les espaces du pack. */
    static String space(int px) {
        StringBuilder sb = new StringBuilder();
        int base = px < 0 ? 0xF801 : 0xF811;
        int rest = Math.abs(px);
        for (int bit = 7; bit >= 0; bit--) {
            while (rest >= (1 << bit)) {
                sb.append((char) (base + bit));
                rest -= 1 << bit;
            }
        }
        return sb.toString();
    }

    static Component bar(int level, double progress, int tick, int style) {
        int fill = (int) Math.max(0, Math.min(LEVELS - 1, Math.floor(progress * (LEVELS - 1))));
        int cycle = tick % 16;                                   // 8 images de reflet, puis une pause
        int frame = cycle < FRAMES ? cycle : 0;
        String number = String.valueOf(level);
        int variant = Math.min(number.length(), 3) - 1;          // la coupure faite pour 1, 2 ou 3 chiffres
        int barCode = 0xE000 + (style * 3 + variant) * 0x130 + fill * FRAMES + frame;
        int textWidth = LV_ADVANCE + DIGIT_ADVANCE * number.length();
        int half = textWidth / 2;
        // tout le texte a une largeur nulle : la barre part a 91 pixels a gauche du centre (comme celle du jeu), puis
        // on revient sous le centre pour ecrire "LV.12" centre dans la coupure, et on revient au centre a la fin
        TextComponent.Builder out = Component.text();
        out.append(Component.text(space(-91) + (char) barCode + space(-(BAR_ADVANCE - 91) - half))
                .font(BAR_FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none()));
        StringBuilder text = new StringBuilder().append((char) (0xE500 + style));
        for (int i = 0; i < number.length(); i++) {
            text.append((char) (0xE510 + style * 10 + (number.charAt(i) - '0')));
        }
        out.append(Component.text(text.toString()).font(TEXT_FONT).color(NamedTextColor.WHITE)
                .shadowColor(ShadowColor.none()));
        out.append(Component.text(space(-(textWidth - half))).font(BAR_FONT));
        return out.build();
    }
}
