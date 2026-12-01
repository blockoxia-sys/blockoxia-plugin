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
 * pile a la place de la barre d'XP. Au MILIEU de la barre (coupee en deux, comme Paladium), "LVL 12" en Montserrat
 * (degrade qui ondule) ; il ne touche ni les coeurs ni la nourriture. La barre va du rouge
 * emeraude a l'or, un reflet la balaie toutes les 2,4 secondes.
 * Un autre message d'action (une quete, un decor pose...) passe d'abord : pause(joueur, duree) laisse la place.
 * LES CODES SONT AUSSI DANS LE PACK (HUD_FIRST, HUD_LEVELS, HUD_FRAMES, HUD_SPACES) : les changer des deux cotes. */
public final class NiveauHud {
    private static final Key BAR_FONT = Key.key("blockoxia", "hud");
    private static final Key TEXT_FONT = Key.key("blockoxia", "hud_texte");
    private static final int LEVELS = 37, FRAMES = 8;
    // COMME PALADIUM (Meox, 01/12) : "LVL 12" au milieu de la barre, coupee en deux ; une barre par nombre de chiffres
    private static final int[] BAR_FIRST = {0xE400, 0xE800, 0xEC00};
    private static final int BAR_ADVANCE = 183;            // 182 pixels + 1 d'espace (police bitmap)
    private static final int LVL_ADVANCE = 20, DIGIT_ADVANCE = 9, GAP = 1;   // "LVL" 19 px, chiffres 8 px (+ 1)
    private static final int TIGHT = 1;                                       // les chiffres serres d'1 pixel
    private static final int LVL_FIRST = 0xE500, DIGIT_FIRST = 0xE510;         // le texte Montserrat du pack
    private static final Map<UUID, Long> PAUSED = new ConcurrentHashMap<>();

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

    void enable() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 40L, 3L);
    }

    private void refresh() {
        tick++;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!niveaux.showsBar(p)) {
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
            p.sendActionBar(bar((int) l[0], (double) l[1] / Math.max(1, l[2]), tick));
        }
    }

    /** Un decalage horizontal de "px" pixels (negatif : a gauche), avec les espaces de la police blockoxia:hud. */
    private static String space(int px) {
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

    static Component bar(int level, double progress, int tick) {
        int lvlFirst = LVL_FIRST, digitFirst = DIGIT_FIRST;
        int fill = (int) Math.max(0, Math.min(LEVELS - 1, Math.floor(progress * (LEVELS - 1))));
        int cycle = tick % 16;                                   // 8 images de reflet, puis une pause
        int frame = cycle < FRAMES ? cycle : 0;
        String number = String.valueOf(level);
        int textWidth = LVL_ADVANCE + GAP + DIGIT_ADVANCE * number.length() - TIGHT * (number.length() - 1);
        int barFirst = BAR_FIRST[Math.min(number.length(), 3) - 1];
        int half = textWidth / 2;
        // tout le texte a une largeur nulle : la barre part a 91 pixels a gauche du centre (comme celle du jeu), puis
        // on revient sous le centre pour ecrire "LVL 12" centre au-dessus, et on revient au centre a la fin
        TextComponent.Builder out = Component.text();
        out.append(Component.text(space(-91) + (char) (barFirst + fill * FRAMES + frame) + space(-(BAR_ADVANCE - 91) - half))
                .font(BAR_FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none()));
        // "LVL" en Montserrat : 8 images d'un degrade or -> rouge qui ondule ; les chiffres dessines par le pack
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < number.length(); i++) {
            if (i > 0) {
                digits.append(space(-TIGHT));
            }
            digits.append((char) (digitFirst + (number.charAt(i) - '0')));
        }
        out.append(Component.text(String.valueOf((char) (lvlFirst + (tick / 2) % FRAMES))).font(TEXT_FONT)
                .color(NamedTextColor.WHITE).shadowColor(ShadowColor.none()));
        out.append(Component.text(space(GAP)).font(BAR_FONT));
        out.append(Component.text(digits.toString()).font(TEXT_FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none()));
        out.append(Component.text(space(-(textWidth - half))).font(BAR_FONT));
        return out.build();
    }
}
