package fr.blockox.hub;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** LA POLICE DU JEU, mesuree : la largeur de chaque lettre (lue dans le client 26.3 : ascii.png, accented.png ; 6 pour
 * toutes les autres, 4 pour l'espace) et les espaces de nos polices du pack ( + k = -2^k,  + k = +2^k,
 * les memes codes dans blockoxia:nouveautes et blockoxia:guide). Sert a placer des images et du texte au pixel pres
 * (le panneau des nouveautes, la bulle de Leon) et a couper un texte en lignes. */
public final class PoliceJeu {
    private static final char SPACE_NEG = '', SPACE_POS = '';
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

    private PoliceJeu() {
    }

    public static int width(String s) {
        int w = 0;
        for (char c : s.toCharArray()) {
            w += WIDTHS.getOrDefault(c, 6);
        }
        return w;
    }

    /** Coupe un texte trop long (avec "..." du jeu) pour qu'il tienne dans max pixels. */
    public static String fit(String s, int max) {
        if (width(s) <= max) {
            return s;
        }
        while (!s.isEmpty() && width(s) + 8 > max) {
            s = s.substring(0, s.length() - 1);
        }
        return s.stripTrailing() + "…";
    }

    /** Un deplacement de d pixels (negatif : vers la gauche), en espaces de nos polices (puissances de 2). */
    public static String space(int d) {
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

    /** Coupe un texte en lignes d'au plus max pixels (aux espaces ; un mot trop long est coupe avec "..."). */
    public static List<String> wrap(String s, int max) {
        List<String> lines = new ArrayList<>();
        String cur = "";
        for (String word : s.trim().split("\\s+")) {
            String test = cur.isEmpty() ? word : cur + " " + word;
            if (width(test) <= max || cur.isEmpty()) {
                cur = width(test) <= max ? test : fit(test, max);
            } else {
                lines.add(cur);
                cur = width(word) <= max ? word : fit(word, max);
            }
        }
        if (!cur.isEmpty()) {
            lines.add(cur);
        }
        return lines;
    }
}
