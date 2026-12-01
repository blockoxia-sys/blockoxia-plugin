package fr.blockox.plots;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;

/** Les textes des parcelles : couleurs du site (or, gris doux), jamais en italique (Minecraft met les noms d'objets en italique). */
final class Txt {
    static final int GOLD = 0xFFB320;
    static final int TEXT = 0xE8E8EE;
    static final int MUTED = 0xA0A0AE;
    static final int GREEN = 0x55E08A;
    static final int RED = 0xFF6262;
    static final int AQUA = 0x4FF3E6;
    private static final Component PREFIX = b("Parcelles", GOLD).append(c(" » ", 0x6E6E7A));

    private Txt() {
    }

    static Component c(String text, int rgb) {
        return Component.text(text, TextColor.color(rgb)).decoration(TextDecoration.ITALIC, false);
    }

    static Component b(String text, int rgb) {
        return c(text, rgb).decoration(TextDecoration.BOLD, true);
    }

    /** Une ligne de description : "Nom : valeur", le nom en gris, la valeur en clair. */
    static Component kv(String key, String value, int rgb) {
        return c(key + " : ", MUTED).append(c(value, rgb));
    }

    static void say(Player p, String text) {
        p.sendMessage(PREFIX.append(c(text, TEXT)));
    }

    static void good(Player p, String text) {
        p.sendMessage(PREFIX.append(c(text, GREEN)));
    }

    static void bad(Player p, String text) {
        p.sendMessage(PREFIX.append(c(text, RED)));
    }

    static String date(long millis) {
        return new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(new Date(millis));
    }

    static String plural(int n, String word) {
        return n + " " + word + (n > 1 ? "s" : "");
    }
}
