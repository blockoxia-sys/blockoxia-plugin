package fr.blockox.grades;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/** Les grades, vus partout : dans Tab, au-dessus de la tete et dans le chat. Le grade vient d'une permission
 * (blockoxia.grade.diamant...), donnee par un groupe LuckPerms. Le badge est une IMAGE du pack (Glyphs) ; DIAMANT et
 * PREMIUM ont un reflet qui passe dessus (16 images qui se suivent), le pseudo Premium est en or anime. */
public final class GradesModule implements Listener {
    /** Dans l'ordre : le premier grade trouve gagne. name = couleur du pseudo ; shine = le reflet qui passe. */
    enum Grade {
        DEV("DEV", 0xFF6A6A, 0xFF9A3C, '\uE000', (char) 0, 0xFFFFFF, NamedTextColor.WHITE),
        PREMIUM("PREMIUM", 0xFF9AE0, 0xA45BFF, '\uE001', '\uE100', 0xFFC531, NamedTextColor.GOLD),
        DIAMANT("DIAMANT", 0x9AFBF3, 0x18B3A8, '\uE002', '\uE110', 0x4FF3E6, NamedTextColor.AQUA),
        OR("OR", 0xFFE066, 0xE0950E, '\uE003', (char) 0, 0xFFC531, NamedTextColor.GOLD),
        FER("FER", 0xF2F4F7, 0x9AA0A8, '\uE004', (char) 0, 0xC9CED6, NamedTextColor.GRAY),
        JOUEUR("JOUEUR", 0xFFFFFF, 0x8FD3FF, '\uE005', (char) 0, 0xB4B4BE, NamedTextColor.GRAY);

        final String tag;
        final int c1, c2, nameColor;
        /** glyph = l'image du badge ; shineBase = la 1re des 16 images du reflet (0 : ce badge ne brille pas). */
        final char glyph, shineBase;
        final boolean shine;
        final NamedTextColor team;

        Grade(String tag, int c1, int c2, char glyph, char shineBase, int name, NamedTextColor team) {
            this.tag = tag;
            this.c1 = c1;
            this.c2 = c2;
            this.glyph = glyph;
            this.shineBase = shineBase;
            this.shine = shineBase != 0;
            this.nameColor = name;
            this.team = team;
        }

        String permission() {
            return "blockoxia.grade." + name().toLowerCase();
        }

        /** Les equipes sont triees par nom dans Tab : le DEV en haut, les joueurs sans grade en bas. */
        String teamName() {
            return "bx" + ordinal() + "_" + name().toLowerCase();
        }
    }

    private static final int FRAME_TICKS = 2;
    private static final int SHINE_PAUSE = 22; // images d'attente entre deux reflets
    private final JavaPlugin plugin;
    private final Map<UUID, Grade> grades = new ConcurrentHashMap<>();
    private int frame;
    /** Ce qu'un autre module met AVANT le pseudo dans Tab (la Prison : [P1][C], Matheo 01/12). Vide par defaut. */
    private java.util.function.Function<Player, Component> avantPseudo = p -> Component.empty();

    public GradesModule(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // le tableau des scores n'existe qu'une fois les mondes charges : on attend que le serveur tourne
        Bukkit.getScheduler().runTaskTimer(plugin, this::animate, 20L, FRAME_TICKS);
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 20L, 100L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::flyTrail, 20L, TRAIL_TICKS);
    }

    // ---------- la trainee sous les pieds en vol ----------
    private static final int TRAIL_TICKS = 3;
    private final Map<UUID, Location> lastTrail = new ConcurrentHashMap<>();

    /** Quelques poussieres qui passent d'une couleur a l'autre (celles du grade), juste sous les pieds de qui vole.
     * Leger : 5 grains de poussiere + 4 petits nuages toutes les 3 ticks par joueur en vol, une petite bouffee de temps en temps s'il fait du
     * surplace, et seuls les joueurs proches les recoivent. */
    private void flyTrail() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isFlying() || p.getGameMode() == GameMode.SPECTATOR || p.isInvisible()) {
                lastTrail.remove(p.getUniqueId());
                continue;
            }
            Location at = p.getLocation();
            Location last = lastTrail.get(p.getUniqueId());
            boolean moved = last == null || last.getWorld() != at.getWorld() || last.distanceSquared(at) > 0.02;
            if (!moved && frame % 4 != 0) {
                continue;
            }
            lastTrail.put(p.getUniqueId(), at);
            Grade g = grades.getOrDefault(p.getUniqueId(), Grade.JOUEUR);
            Particle.DustTransition dust = new Particle.DustTransition(
                    Color.fromRGB(g.c1), Color.fromRGB(g.c2), moved ? 0.9f : 0.7f);
            p.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, at.getX(), at.getY() - 0.08, at.getZ(),
                    moved ? 5 : 2, 0.22, 0.04, 0.22, 0, dust);
            // (Meox, 02/12 : "plus intense, en mode nuage") : de petits nuages blancs sous les pieds, qui s'etirent derriere
            p.getWorld().spawnParticle(Particle.CLOUD, at.getX(), at.getY() - 0.2, at.getZ(),
                    moved ? 4 : 2, 0.28, 0.05, 0.28, 0.012);
        }
    }

    private Grade gradeOf(Player p) {
        for (Grade g : Grade.values()) {
            if (g == Grade.JOUEUR || p.hasPermission(g.permission())) {
                return g;
            }
        }
        return Grade.JOUEUR;
    }

    // ---------- les couleurs ----------
    private static int lerp(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** Un texte en degrade de c1 a c2 ; si pos >= 0, un reflet blanc centre sur la lettre pos. */
    private static Component gradient(String text, int c1, int c2, double pos, boolean bold) {
        TextComponent.Builder out = Component.text();
        int n = text.length();
        for (int i = 0; i < n; i++) {
            int base = lerp(c1, c2, n == 1 ? 0 : i / (double) (n - 1));
            double glow = pos < -50 ? 0 : Math.max(0, 1 - Math.abs(i - pos) / 1.6);
            out.append(Component.text(text.charAt(i), TextColor.color(lerp(base, 0xFFFFFF, glow * 0.85))));
        }
        Component c = out.build();
        return bold ? c.decorate(TextDecoration.BOLD) : c;
    }

    /** Ou est le reflet a cette image : il traverse le mot, puis attend un moment. */
    private double shinePos(String text) {
        int travel = text.length() + 6;
        int f = frame % (travel + SHINE_PAUSE);
        return f < travel ? f - 3 : -100;
    }

    /** L'image du badge ; animee, celle du reflet qui passe (16 images), puis une pause sur le badge seul. */
    private Component badge(Grade g, boolean animated) {
        char c = g.glyph;
        if (animated && g.shine) {
            int f = frame % (Glyphs.SHINE_FRAMES + SHINE_PAUSE);
            if (f < Glyphs.SHINE_FRAMES) {
                c = (char) (g.shineBase + f);
            }
        }
        return Glyphs.of(c);
    }

    private Component name(Grade g, String name, boolean animated) {
        if (g == Grade.PREMIUM) {
            // l'or anime du Premium : le meme reflet, decale, passe sur le pseudo
            return gradient(name, 0xFFD34D, 0xFFB020, animated ? shinePos(name) - 2 : -100, false);
        }
        return Component.text(name, TextColor.color(g.nameColor));
    }

    // ---------- Tab, tete, chat ----------
    private Team team(Scoreboard board, Grade g) {
        Team team = board.getTeam(g.teamName());
        if (team == null) {
            team = board.registerNewTeam(g.teamName());
        }
        team.color(g.team);
        // pas de collision entre joueurs (Meox, 03/12 : "ca evite les bugs" : on ne se pousse plus au spawn, sur les
        // socles, dans les mines). Reglee sur les equipes des grades, sur chaque tableau : le serveur lit le tableau
        // principal, le jeu du joueur lit le sien. Le reglage de Paper (enable-player-collisions) ne marcherait pas :
        // il range les joueurs dans sa propre equipe, et un joueur n'a qu'une equipe par tableau.
        if (team.getOption(Team.Option.COLLISION_RULE) != Team.OptionStatus.NEVER) {
            team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
        }
        return team;
    }

    /** Tous les tableaux de score en service : le principal, et ceux qu'un joueur a a lui (le tableau du hub). Les
     * equipes des grades doivent exister sur chacun : sinon, ce joueur ne voit plus les badges au-dessus des tetes. */
    private Set<Scoreboard> boards() {
        Set<Scoreboard> set = Collections.newSetFromMap(new IdentityHashMap<>());
        set.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player p : Bukkit.getOnlinePlayers()) {
            set.add(p.getScoreboard());
        }
        return set;
    }

    private void place(Scoreboard board, Player p, Grade g) {
        Team team = team(board, g);
        if (!team.hasEntry(p.getName())) {
            team.addEntry(p.getName());
        }
        Component prefix = badge(g, false).append(Component.text(" "));
        if (!g.shine && !prefix.equals(team.prefix())) {
            team.prefix(prefix);
        }
    }

    private void refresh(Player p) {
        Grade g = gradeOf(p);
        grades.put(p.getUniqueId(), g);
        for (Scoreboard board : boards()) {
            place(board, p, g);
        }
        if (!g.shine && g != Grade.PREMIUM) {
            p.playerListName(avantPseudo.apply(p).append(badge(g, false)).append(Component.text(" "))
                    .append(name(g, p.getName(), false)));
        }
    }

    /** Un module (la Prison) choisit ce qui s'affiche avant le pseudo dans Tab. */
    public void avantPseudoTab(java.util.function.Function<Player, Component> f) {
        avantPseudo = f == null ? p -> Component.empty() : f;
    }

    /** A appeler quand ce qui est avant le pseudo change (nouveau rang, changement de monde...). */
    public void rafraichirTab(Player p) {
        if (p.isOnline()) {
            refresh(p);
        }
    }

    /** Un tableau tout neuf (celui du hub) recoit les equipes et les joueurs de chaque grade. */
    public void syncBoard(Scoreboard board) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Grade g = grades.get(p.getUniqueId());
            if (g != null) {
                place(board, p, g);
            }
        }
        for (Grade g : Grade.values()) {
            if (g.shine) {
                team(board, g).prefix(badge(g, true).append(Component.text(" ")));
            }
        }
    }

    // ---------- ce que le tableau du hub affiche ----------
    /** Le pseudo du joueur, a la couleur de son grade (l'or anime pour le Premium). */
    public Component nameOf(Player p) {
        return name(grades.getOrDefault(p.getUniqueId(), Grade.JOUEUR), p.getName(), true);
    }

    /** Son badge, qui brille comme dans Tab (JOUEUR s'il n'a pas de grade). */
    public Component badgeOf(Player p) {
        return badge(grades.getOrDefault(p.getUniqueId(), Grade.JOUEUR), true);
    }

    /** Un mot en degrade avec le reflet qui passe, au meme rythme que les badges. */
    public Component shimmer(String text, int c1, int c2) {
        return gradient(text, c1, c2, shinePos(text), true);
    }

    private void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            refresh(p);
        }
    }

    /** Toutes les 2 ticks : le reflet avance, sur les badges qui brillent (Tab et au-dessus de la tete). */
    private void animate() {
        frame++;
        if (Bukkit.getScoreboardManager() == null) {
            return;
        }
        for (Scoreboard board : boards()) {
            for (Grade g : Grade.values()) {
                if (g.shine) {
                    team(board, g).prefix(badge(g, true).append(Component.text(" ")));
                }
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            Grade g = grades.get(p.getUniqueId());
            if (g != null && (g.shine || g == Grade.PREMIUM)) {
                p.playerListName(avantPseudo.apply(p).append(badge(g, true)).append(Component.text(" "))
                        .append(name(g, p.getName(), true)));
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (e.getPlayer().isOnline()) {
                refresh(e.getPlayer());
            }
        }, 2L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        grades.remove(e.getPlayer().getUniqueId());
        lastTrail.remove(e.getPlayer().getUniqueId());
    }

    /** Le chat : badge, pseudo en couleur, puis le message. Un message ne bouge plus une fois ecrit : badge sans reflet. */
    @EventHandler
    public void onChat(AsyncChatEvent e) {
        Grade g = grades.getOrDefault(e.getPlayer().getUniqueId(), Grade.JOUEUR);
        Component head = badge(g, false).append(Component.text(" "));
        Component who = name(g, e.getPlayer().getName(), false);
        e.renderer((source, displayName, message, viewer) -> head.append(who)
                .append(Component.text(" » ", TextColor.color(0x6E6E7A))).append(message.color(TextColor.color(0xF0F0F4))));
    }
}
