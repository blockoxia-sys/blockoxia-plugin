package fr.blockox.niveaux;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** LA BARRE DE NIVEAU DU HUB (Meox, 01/12 : "toujours pas de LVL bar UI" : en creatif, le jeu cache sa barre d'XP).
 * Notre propre barre, dessinee par le pack (polices blockoxia:hud et blockoxia:hud_texte, voir hud_files dans
 * Blockoxia_Pack/construire_pack.py) et envoyee dans le texte d'action : elle se voit dans TOUS les modes de jeu,
 * pile a la place de la barre d'XP. Au-dessus, "LVL 12" aux lettres en degrade qui ondule ; la barre va du rouge
 * emeraude a l'or, un reflet la balaie toutes les 2,4 secondes.
 * Un autre message d'action (une quete, un decor pose...) passe d'abord : pause(joueur, duree) laisse la place.
 * LES CODES SONT AUSSI DANS LE PACK (HUD_FIRST, HUD_LEVELS, HUD_FRAMES, HUD_SPACES) : les changer des deux cotes. */
public final class NiveauHud {
    private static final Key BAR_FONT = Key.key("blockoxia", "hud");
    private static final Key TEXT_FONT = Key.key("blockoxia", "hud_texte");
    private static final int LEVELS = 37, FRAMES = 8, FIRST = 0xE400;
    private static final int BAR_ADVANCE = 183;            // 182 pixels + 1 d'espace (police bitmap)
    private static final int LETTER = 6, GAP = 3;          // "L", "V" et les chiffres font 6 pixels de large
    private static final TextColor GOLD = TextColor.color(0xFFC448), RED = TextColor.color(0xEC3058),
            NUMBER = TextColor.color(0xFFF2D2);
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
        int fill = (int) Math.max(0, Math.min(LEVELS - 1, Math.floor(progress * (LEVELS - 1))));
        int cycle = tick % 16;                                   // 8 images de reflet, puis une pause
        int frame = cycle < FRAMES ? cycle : 0;
        String number = String.valueOf(level);
        int textWidth = 3 * LETTER + GAP + LETTER * number.length();
        int half = textWidth / 2;
        // tout le texte a une largeur nulle : la barre part a 91 pixels a gauche du centre (comme celle du jeu), puis
        // on revient sous le centre pour ecrire "LVL 12" centre au-dessus, et on revient au centre a la fin
        TextComponent.Builder out = Component.text();
        out.append(Component.text(space(-91) + (char) (FIRST + fill * FRAMES + frame) + space(-(BAR_ADVANCE - 91) - half))
                .font(BAR_FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none()));
        String word = "LVL";
        for (int i = 0; i < word.length(); i++) {
            double wave = (Math.sin(tick * 0.25 - i * 0.9) + 1) / 2;
            out.append(Component.text(word.charAt(i)).font(TEXT_FONT).color(TextColor.lerp((float) wave, GOLD, RED)));
        }
        out.append(Component.text(space(GAP)).font(BAR_FONT));
        out.append(Component.text(number).font(TEXT_FONT).color(NUMBER));
        out.append(Component.text(space(-(textWidth - half))).font(BAR_FONT));
        return out.build();
    }
}
