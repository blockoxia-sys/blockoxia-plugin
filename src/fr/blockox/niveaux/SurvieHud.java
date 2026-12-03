package fr.blockox.niveaux;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import org.bukkit.entity.Player;

/** LA BARRE DE SURVIE (Meox, 03/12, maquette A : "je prefere la A, avec la level bar bien mise").
 * En Survie, deux barres egales entre les coeurs et la barre d'objets, dessinees par le pack (police
 * blockoxia:hud_survie, hud_survie_files dans Blockoxia_Pack/construire_pack.py) et envoyees dans le texte d'action :
 * en haut l'XP du joueur (la vraie, celle des enchantements) en bleu ciel electrique, dessous NOTRE niveau Blockoxia en
 * vert avec "LV.8" en petit dans sa coupure ; le niveau d'XP en gros chiffres bleus entre les coeurs et la nourriture
 * (le pack efface la barre et le "LVL x" du jeu). NiveauHud l'envoie, avec les memes pauses que la barre du hub.
 * LES CODES SONT AUSSI DANS LE PACK (SURVIE_*) : les changer des deux cotes. */
final class SurvieHud {
    private static final Key FONT = Key.key("blockoxia", "hud_survie");
    private static final int LEVELS = 37, FRAMES = 8;
    private static final int BAR_ADVANCE = 183;                     // 182 pixels + 1
    private static final int BLEU = 0xE000, VERT = 0xE200, VARIANTE = 0x130;
    private static final int LV = 0xE700, PETITS = 0xE710, GROS = 0xE720;
    private static final int LV_ADVANCE = 8, PETIT_ADVANCE = 4, GROS_ADVANCE = 6;

    private SurvieHud() {
    }

    /** Les mondes de la Survie (survie, survie_nether, survie_the_end). */
    static boolean applies(Player p) {
        return p.getWorld().getName().startsWith("survie");
    }

    private static int fill(double progress) {
        return (int) Math.max(0, Math.min(LEVELS - 1, Math.floor(progress * (LEVELS - 1))));
    }

    /** xpLevel, xpProgress : l'XP du jeu ; level, progress : le niveau Blockoxia. Largeur totale nulle : centre. */
    static Component bar(int xpLevel, float xpProgress, int level, double progress, int tick) {
        int cycle = tick % 16;                                      // 8 images de reflet, puis une pause
        int frame = cycle < FRAMES ? cycle : 0;
        String lv = String.valueOf(level);
        int variant = Math.min(lv.length(), 3) - 1;                 // la coupure faite pour 1, 2 ou 3 chiffres
        StringBuilder s = new StringBuilder();
        // les deux barres, parties a 91 pixels a gauche du centre (comme celle du jeu), l'une sur l'autre
        s.append(NiveauHud.space(-91)).append((char) (BLEU + fill(xpProgress) * FRAMES + frame));
        s.append(NiveauHud.space(-BAR_ADVANCE));
        s.append((char) (VERT + variant * VARIANTE + fill(progress) * FRAMES + frame));
        s.append(NiveauHud.space(-(BAR_ADVANCE - 91)));
        // "LV.8" en petit, centre dans la coupure de la verte, puis retour au centre
        int width = LV_ADVANCE + PETIT_ADVANCE * lv.length();
        int half = (width - 1) / 2;
        s.append(NiveauHud.space(-half)).append((char) LV);
        for (int i = 0; i < lv.length(); i++) {
            s.append((char) (PETITS + (lv.charAt(i) - '0')));
        }
        s.append(NiveauHud.space(half - width));
        // le niveau d'XP en gros chiffres bleus (comme le jeu : rien au niveau 0), puis retour au centre
        if (xpLevel > 0) {
            String xp = String.valueOf(xpLevel);
            int w = GROS_ADVANCE * xp.length();
            int h = (w - 1) / 2;
            s.append(NiveauHud.space(-h));
            for (int i = 0; i < xp.length(); i++) {
                s.append((char) (GROS + (xp.charAt(i) - '0')));
            }
            s.append(NiveauHud.space(h - w));
        }
        return Component.text(s.toString()).font(FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none());
    }
}
