package fr.blockox.hub;

import fr.blockox.Site;
import fr.blockox.grades.Glyphs;
import java.net.URI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.ServerLinks;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** La liste des joueurs (touche Tab), facon gros serveur : le logo BLOCKOXIA en image, le mode ou l'on est (en grand),
 * le nombre de joueurs et le ping ; en bas, ou trouver la boutique. Les badges des lignes viennent de GradesModule.
 * Aussi : les liens du menu Echap (le bouton "Boutique, site et wiki", nomme par le pack). */
public final class TabList implements Listener {
    private static final String SITE = Site.URL;
    private static final int GRAY = 0x8A8A98, DARK = 0x5A5A66, WHITE = 0xF2F2F6, GOLD = 0xFFB320;
    private final JavaPlugin plugin;

    public TabList(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 40L, 20L);
        pauseLinks();
    }

    /** Les liens du menu Echap. Envoyes a chaque joueur a sa connexion : les poser au demarrage suffit. */
    private static void pauseLinks() {
        ServerLinks links = Bukkit.getServerLinks();
        for (ServerLinks.ServerLink link : links.getLinks()) {
            links.removeLink(link);
        }
        links.addLink(Component.text("Boutique", TextColor.color(GOLD)), URI.create(SITE + "boutique.html"));
        links.setLink(ServerLinks.Type.WEBSITE, URI.create(SITE));
        links.addLink(Component.text("Wiki et commandes"), URI.create(SITE + "wiki.html"));
        links.setLink(ServerLinks.Type.SUPPORT, URI.create(SITE + "support.html"));
        // IDEE A FAIRE (30/11/2026) : le lien Discord (ServerLinks.Type.COMMUNITY) quand l'invitation existera
    }

    private static int modeOf(Player p) {
        String world = p.getWorld().getName();
        if (world.startsWith("survie")) {
            return Glyphs.MODE_SURVIE;
        }
        if (world.startsWith("creatif")) {
            return Glyphs.MODE_CREATIF;
        }
        return Glyphs.MODE_HUB;
    }

    private static Component text(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    /** Le bandeau (42 pixels de haut) deborde vers le haut : il recouvre les 4 lignes vides au-dessus de lui. */
    private static Component header(Player p) {
        int online = Bukkit.getOnlinePlayers().size(), ping = p.getPing();
        int pingColor = ping < 80 ? 0x55E08A : ping < 160 ? 0xFFD34D : 0xFF6A6A;
        Component nl = Component.newline();
        return Component.text()
                .append(nl).append(nl).append(nl).append(nl)
                .append(Glyphs.banner(modeOf(p))).append(nl)
                .append(text(String.valueOf(online), WHITE)).append(text(online > 1 ? " joueurs connectés" : " joueur connecté", GRAY))
                .append(text("   ·   ", DARK)).append(text(ping + " ms", pingColor)).append(nl)
                .build();
    }

    private static final Component FOOTER = Component.text()
            .append(Component.newline())
            .append(text("Boutique, wiki, nouveautés : ", GRAY)).append(text(Site.NAME, GOLD))
            .append(Component.newline())
            .append(text("ou Échap ▸ Boutique, site et wiki", DARK))
            .append(Component.newline())
            .build();

    private void update(Player p) {
        p.sendPlayerListHeaderAndFooter(header(p), FOOTER);
    }

    private void updateAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            update(p);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        update(e.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        update(e.getPlayer());
    }
}
