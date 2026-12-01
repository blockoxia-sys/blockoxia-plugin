package fr.blockox.staff;

import fr.blockox.niveaux.NiveauHud;
import java.time.Duration;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** LE TEST DES CADRES D'UI (Meox, 01/12 : "montre-moi OU tu peux mettre des cadres d'UI sur l'interface joueur").
 * /uitest : pendant 15 secondes, un cadre dans chaque calque du jeu, dessine par le pack (police blockoxia:ui_test,
 * Blockoxia_Pack/construire_pack.py ui_test_files) :
 * - en HAUT : le titre d'une bossbar BLANCHE (le pack rend les bossbars blanches invisibles : seul le cadre reste) ;
 * - au CENTRE : le titre (le jeu le grossit 4 fois : le cadre est dessine en consequence) ;
 * - en BAS : le texte d'action, a gauche et a droite de la barre d'objets, et au-dessus des coeurs.
 * A l'horizontale, chaque cadre est place ou l'on veut par des espaces negatifs (un texte de largeur nulle).
 * LES CODES SONT AUSSI DANS LE PACK (UI_PANELS) : les changer des deux cotes. */
public final class UiTest implements CommandExecutor {
    private static final Key FONT = Key.key("blockoxia", "ui_test");
    private static final char TOP = '', CENTER = '', LEFT = '', RIGHT = '', ABOVE = '';
    private static final int PANEL = 101, TITLE_PANEL = 26;       // largeurs avec l'espace de 1 (police bitmap)
    private static final int SECONDS = 15;

    private final JavaPlugin plugin;

    public UiTest(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        if (plugin.getCommand("uitest") != null) {
            plugin.getCommand("uitest").setExecutor(this);
        }
    }

    /** Un decalage de "px" pixels (negatif : a gauche), avec les espaces de la police. */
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

    /** Un cadre centre a "x" pixels du milieu de l'ecran, sans rien decaler apres lui (largeur totale nulle). */
    private static String at(char glyph, int advance, int x) {
        int left = x - (advance - 1) / 2;
        return space(left) + glyph + space(-left - advance);
    }

    private static Component panels(String text) {
        return Component.text(text).font(FONT).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Seul un joueur voit une interface.");
            return true;
        }
        BossBar top = BossBar.bossBar(panels(at(TOP, PANEL, 0)), 1f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
        p.showBossBar(top);
        p.showTitle(Title.title(panels(at(CENTER, TITLE_PANEL, 0)), Component.empty(),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(SECONDS - 1), Duration.ofMillis(500))));
        Component bottom = panels(at(LEFT, PANEL, -149) + at(RIGHT, PANEL, 149) + at(ABOVE, PANEL, 0));
        NiveauHud.pause(p, SECONDS * 1000L + 500);
        for (int s = 0; s < SECONDS; s++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) {
                    p.sendActionBar(bottom);
                }
            }, s * 20L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> p.hideBossBar(top), SECONDS * 20L);
        p.sendMessage(Component.text("Test des cadres d'UI : 15 secondes. En haut, au centre, en bas à gauche, à droite "
                + "et au-dessus des cœurs.", NamedTextColor.GOLD));
        return true;
    }
}
