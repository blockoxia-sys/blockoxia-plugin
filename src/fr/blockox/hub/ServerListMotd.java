package fr.blockox.hub;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Les deux lignes sous le nom du serveur, dans la liste Multijoueur. server.properties ne connait que 16 couleurs ;
 * ici on a les degrades, comme les gros serveurs. Les espaces de tete centrent les lignes (la case fait ~270 pixels). */
final class ServerListMotd implements Listener {
    private static final Component MOTD = build();

    private static int lerp(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static Component gradient(String text, int c1, int c2, boolean bold) {
        TextComponent.Builder out = Component.text();
        for (int i = 0; i < text.length(); i++) {
            out.append(Component.text(text.charAt(i), TextColor.color(lerp(c1, c2, text.length() == 1 ? 0 : i / (double) (text.length() - 1)))));
        }
        Component c = out.build();
        return bold ? c.decorate(TextDecoration.BOLD) : c;
    }

    private static Component c(String text, int rgb) {
        return Component.text(text, TextColor.color(rgb));
    }

    private static Component build() {
        Component line1 = c("                 ✦ ", 0xFFB320).append(gradient("BLOCKOXIA", 0xFFE066, 0xFF7A1A, true))
                .append(c(" ✦ ", 0xFFB320)).append(c("[26.3]", 0x8A8A96));
        Component dot = c(" • ", 0x55555F);
        Component line2 = c("         ", 0).append(gradient("SURVIE", 0x7CF08F, 0x2FC46A, true)).append(dot)
                .append(gradient("CRÉATIF", 0x8AF8EF, 0x2F9BFF, true)).append(dot)
                .append(c("PRISON ", 0x8A8A96)).append(c("bientôt", 0x6E6E7A).decorate(TextDecoration.ITALIC));
        return line1.append(Component.newline()).append(line2);
    }

    @EventHandler
    public void onPing(PaperServerListPingEvent e) {
        e.motd(MOTD);
    }
}
