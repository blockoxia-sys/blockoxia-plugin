package fr.blockox.grades;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;

/** Les images que le pack Blockoxia ajoute a la police du jeu (Blockoxia_Pack/construire_pack.py : BADGES, SHINE,
 * TITLES). LES CODES SONT LES MEMES DES DEUX COTES : en changer un, c'est le changer dans le pack aussi. */
public final class Glyphs {
    /** Le bandeau du haut de Tab, un par mode (dans cet ordre), coupe en 6 morceaux : le jeu refuse plus de 256 pixels. */
    public static final int MODE_HUB = 0, MODE_SURVIE = 1, MODE_CREATIF = 2, MODE_PRISON = 3;
    private static final int BANNER_PARTS = 6;
    private static final char BANNERS = '\uE300';
    /** Un espace de -1 : recolle deux morceaux d'image (le jeu met 1 pixel apres chaque caractere). */
    private static final char NEG = '\uF801';
    private static final char CARD_GAP = '\uF803';
    private static final char MODE_CARDS = '\uE400';
    /** Le nombre d'images du reflet qui passe sur un badge (shine_xxx_00 a _15). */
    public static final int SHINE_FRAMES = 16;

    private Glyphs() {
    }

    public static Component banner(int mode) {
        TextComponent.Builder out = Component.text();
        for (int i = 0; i < BANNER_PARTS; i++) {
            if (i > 0) {
                out.append(Component.text(String.valueOf(NEG)));
            }
            out.append(of((char) (BANNERS + 8 * mode + i)));
        }
        return out.build();
    }

    /** Les 3 cartes de la fenetre des modes (Survie, Creatif, Prison), 2 morceaux chacune, un petit ecart entre elles. */
    public static Component modeCards() {
        TextComponent.Builder out = Component.text();
        for (int k = 0; k < 3; k++) {
            if (k > 0) {
                out.append(Component.text(String.valueOf(CARD_GAP)));
            }
            out.append(of((char) (MODE_CARDS + 4 * k))).append(Component.text(String.valueOf(NEG)))
                    .append(of((char) (MODE_CARDS + 4 * k + 1)));
        }
        return out.build();
    }

    /** Une image du pack, dans ses vraies couleurs (le blanc ne teinte rien) et sans l'ombre que le jeu met au texte. */
    public static Component of(char c) {
        return Component.text(String.valueOf(c), NamedTextColor.WHITE).shadowColor(ShadowColor.none());
    }
}
