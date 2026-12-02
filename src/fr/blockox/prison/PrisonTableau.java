package fr.blockox.prison;

import fr.blockox.Site;
import fr.blockox.gems.GemsModule;
import fr.blockox.grades.GradesModule;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

/** Ce que le joueur voit dans la Prison : le tableau a droite (dollars, rang, progression, prestige, la mine ou il
 * est et son remplissage) et la barre en haut (progression vers le rang suivant). Hors de la Prison : rien. */
final class PrisonTableau implements Listener {
    private static final String OBJECTIVE = "bx_prison";
    private static final int GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GOLD = 0xFFB320, GREEN = 0x55E08A, RED = 0xE0464E;
    static final int EMERAUDE = 0xFF4A5A, ESSENCE = 0xC08BFF, TOKEN = 0xFFD84A;
    private static final String[] ENTRIES = {"§0", "§1", "§2", "§3", "§4", "§5", "§6", "§7", "§8", "§9", "§a", "§b", "§c",
            "§d", "§e"};

    private final JavaPlugin plugin;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final PrisonMines mines;
    private final PrisonRecolte recolte;
    private final PrisonCaisses caisses;
    private final GradesModule grades;
    private final GemsModule gems;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private final Map<UUID, BossBar> barres = new HashMap<>();
    /** Ce qui est affiche avant le pseudo dans Tab, pour ne le rafraichir que s'il change. */
    private final Map<UUID, String> dansTab = new HashMap<>();

    PrisonTableau(JavaPlugin plugin, PrisonReglages reglages, PrisonJoueurs joueurs, PrisonMines mines, PrisonRecolte recolte,
                  PrisonCaisses caisses,
                  GradesModule grades, GemsModule gems) {
        this.gems = gems;
        this.plugin = plugin;
        this.reglages = reglages;
        this.joueurs = joueurs;
        this.mines = mines;
        this.recolte = recolte;
        this.caisses = caisses;
        this.grades = grades;
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // dans Tab, avant le pseudo : [P1][C] (decision Q46 + Matheo 01/12), seulement pour qui est dans la Prison
        grades.avantPseudoTab(this::prefixeTab);
        Bukkit.getScheduler().runTaskTimer(plugin, this::update, 40L, 10L);
    }

    private static Component line(String key, Component value) {
        return Component.text(key, TextColor.color(GRAY)).append(value);
    }

    private static Component c(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    private void update() {
        Component title = c("⛏ ", RED).append(grades.shimmer("MINES ROUGES", 0xFF6A6A, 0xB0182A)).append(c(" ⛏", RED));
        for (Player p : Bukkit.getOnlinePlayers()) {
            suivreTab(p);
            UUID id = p.getUniqueId();
            Scoreboard board = boards.get(id);
            if (!p.getWorld().getName().equals(reglages.monde)) {
                if (board != null) {
                    boards.remove(id);
                    // on ne rend le tableau commun que si c'est encore le notre (le hub a peut-etre deja mis le sien)
                    if (p.getScoreboard() == board) {
                        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
                    }
                }
                BossBar bar = barres.remove(id);
                if (bar != null) {
                    p.hideBossBar(bar);
                }
                continue;
            }
            if (board == null) {
                board = Bukkit.getScoreboardManager().getNewScoreboard();
                grades.syncBoard(board);
                Objective o = board.registerNewObjective(OBJECTIVE, Criteria.DUMMY, title);
                o.setDisplaySlot(DisplaySlot.SIDEBAR);
                o.numberFormat(NumberFormat.blank());
                boards.put(id, board);
                p.setScoreboard(board);
            }
            Objective o = board.getObjective(OBJECTIVE);
            if (o == null) {
                continue;
            }
            o.displayName(title);
            PrisonJoueurs.Fiche f = joueurs.de(id);
            boolean dernier = f.rang >= reglages.rangs.size() - 1;
            double prix = reglages.prixRang(f.rang, f.prestige);
            // au dernier rang, le prix affiche est celui du prestige (etape 3) ; apres le dernier prestige : barre pleine
            boolean fini = dernier && f.prestige >= reglages.prestigeMax;
            double part = fini ? 1 : Math.min(1, f.dollars / prix);
            Mine m = mines.mineOu(p);
            Component mine = m == null ? c("—", WHITE)
                    : c(m.lettre, WHITE).append(c("  " + (int) Math.round(m.partMinee() * 100) + " % miné", GRAY));
            List<Component> rows = List.of(
                    Component.empty(),
                    grades.nameOf(p),
                    // le rang dans SA couleur (onglet Rangs de l'Excel), avec le numero du passage : [1C] Prisonnier
                    // [Prestige][rang] (Matheo, 01/12) : [P1][C], le rang dans sa couleur ; pas de [P0] avant le 1er prestige
                    line("Rang : ", c(f.prestige > 0 ? "[P" + f.prestige + "]" : "", GOLD)
                            .append(c("[" + reglages.rangs.get(Math.min(f.rang, reglages.rangs.size() - 1)).lettre() + "]",
                                    reglages.couleurRang(f.rang)))),
                    Component.text(" "),
                    line("Argent : ", c(reglages.argent(f.dollars), GREEN)),
                    line("Tokens : ", c("● " + PrisonReglages.nombre(f.tokens), TOKEN)),
                    line("Gemmes : ", c("◆ " + PrisonReglages.nombre(gems.balance(id)), EMERAUDE)),
                    line("Essence : ", c("✦ " + PrisonReglages.nombre(f.essence), ESSENCE)),
                    line(dernier ? "Prestige : " : "Prochain rang : ", c(fini ? "max !" : (int) Math.floor(part * 100) + " %", WHITE)),
                    // un boost actif (etape 4) prend la place des blocs mines, pour qu'on le voie
                    caisses.boostsTexte(f) != null ? line("Boost : ", c(caisses.boostsTexte(f), GREEN))
                            : line("Blocs minés : ", c(PrisonReglages.nombre(f.blocs), WHITE)),
                    line("Sac : ", c(recolte.sac(f) == null ? "— (/pioche)" : recolte.sac(f), WHITE)),
                    Component.text("  "),
                    line("Mine : ", mine),
                    Component.text("   "),
                    c(Site.NAME, GOLD));
            for (int i = 0; i < rows.size(); i++) {
                Score score = o.getScore(ENTRIES[i]);
                score.setScore(rows.size() - i);
                if (!rows.get(i).equals(score.customName())) {
                    score.customName(rows.get(i));
                }
            }
            Component nom = fini ? c("Tu es une légende des Mines Rouges !", GOLD)
                    : dernier ? c("Prestige " + (f.prestige + 1) + " (/prestige) : ", GOLD)
                            .append(c(reglages.argent(f.dollars) + " / " + reglages.argent(prix), GREEN))
                    : c("Rang " + reglages.rangs.get(f.rang + 1).lettre() + " : ", WHITE)
                            .append(c(reglages.argent(f.dollars) + " / " + reglages.argent(prix), GREEN));
            BossBar bar = barres.get(id);
            if (bar == null) {
                bar = BossBar.bossBar(nom, (float) part, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
                barres.put(id, bar);
                p.showBossBar(bar);
            } else {
                bar.name(nom);
                bar.progress((float) part);
            }
        }
    }

    /** [P1][C] (sans [P0]), le prestige en or et le rang dans sa couleur ; rien hors de la Prison. */
    Component prefixeTab(Player p) {
        if (!p.getWorld().getName().equals(reglages.monde) || reglages.rangs.isEmpty()) {
            return Component.empty();
        }
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        int rang = Math.min(f.rang, reglages.rangs.size() - 1);
        return c(f.prestige > 0 ? "[P" + f.prestige + "]" : "", GOLD)
                .append(c("[" + reglages.rangs.get(rang).lettre() + "] ", reglages.couleurRang(rang)));
    }

    /** Rafraichit Tab si le prefixe d'un joueur a change (nouveau rang, prestige, entree ou sortie de la Prison). */
    private void suivreTab(Player p) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        String cle = p.getWorld().getName().equals(reglages.monde) ? f.prestige + "/" + f.rang : "";
        if (!cle.equals(dansTab.get(p.getUniqueId()))) {
            dansTab.put(p.getUniqueId(), cle);
            grades.rafraichirTab(p);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        boards.remove(e.getPlayer().getUniqueId());
        barres.remove(e.getPlayer().getUniqueId());
        dansTab.remove(e.getPlayer().getUniqueId());
    }
}
