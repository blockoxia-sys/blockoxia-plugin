package fr.blockox.hub;

import fr.blockox.Site;
import fr.blockox.gems.GemsModule;
import fr.blockox.grades.GradesModule;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

/** Le tableau a droite de l'ecran, dans le hub seulement : le joueur, son grade, qui joue ou, le site. Chaque joueur a
 * son tableau (son pseudo, son grade) ; en quittant le hub, il retrouve le tableau commun (rien a droite). */
public final class HubBoard implements Listener {
    private static final String HUB = "hub";
    private static final String OBJECTIVE = "bx_hub";
    private static final int GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GOLD = 0xFFB320;
    private static final String[] ENTRIES = {"§0", "§1", "§2", "§3", "§4", "§5", "§6", "§7", "§8", "§9"};

    private final JavaPlugin plugin;
    private final GradesModule grades;
    private final GemsModule gems;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private int tick;

    public HubBoard(JavaPlugin plugin, GradesModule grades, GemsModule gems) {
        this.plugin = plugin;
        this.grades = grades;
        this.gems = gems;
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getPluginManager().registerEvents(new ServerListMotd(), plugin);
        // le titre brille toutes les 2 ticks (comme les badges) ; les lignes changent 2 fois par seconde
        Bukkit.getScheduler().runTaskTimer(plugin, this::update, 40L, 2L);
    }

    private static Component line(String key, Component value) {
        return Component.text(key, TextColor.color(GRAY)).append(value);
    }

    private void update() {
        tick++;
        boolean lines = tick % 5 == 0;
        int online = Bukkit.getOnlinePlayers().size(), survie = 0, creatif = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            String world = p.getWorld().getName();
            if (world.startsWith("survie")) {
                survie++;
            } else if (world.startsWith("creatif")) {
                creatif++;
            }
        }
        Component title = Component.text("✦ ", TextColor.color(GOLD)).append(grades.shimmer("BLOCKOXIA", 0xFFE066, 0xFF8A1F))
                .append(Component.text(" ✦", TextColor.color(GOLD)));
        for (Player p : Bukkit.getOnlinePlayers()) {
            Scoreboard board = boards.get(p.getUniqueId());
            if (!p.getWorld().getName().equals(HUB)) {
                if (board != null) {
                    boards.remove(p.getUniqueId());
                    p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
                }
                continue;
            }
            if (board == null) {
                board = Bukkit.getScoreboardManager().getNewScoreboard();
                grades.syncBoard(board);
                Objective objective = board.registerNewObjective(OBJECTIVE, Criteria.DUMMY, title);
                objective.setDisplaySlot(DisplaySlot.SIDEBAR);
                objective.numberFormat(NumberFormat.blank());
                boards.put(p.getUniqueId(), board);
                p.setScoreboard(board);
                lines = true;
            }
            Objective objective = board.getObjective(OBJECTIVE);
            if (objective == null) {
                continue;
            }
            objective.displayName(title);
            if (!lines) {
                continue;
            }
            List<Component> rows = List.of(
                    Component.empty(),
                    grades.nameOf(p),
                    line("Grade : ", grades.badgeOf(p)),
                    line("Gemmes : ", gems.amount(p.getUniqueId())),
                    Component.text(" "),
                    line("En ligne : ", Component.text(online, TextColor.color(WHITE))),
                    line("Survie : ", Component.text(survie, TextColor.color(0x55E08A)))
                            .append(line("   Créatif : ", Component.text(creatif, TextColor.color(0x4FF3E6)))),
                    Component.text("  "),
                    Component.text(Site.NAME, TextColor.color(GOLD)));
            for (int i = 0; i < rows.size(); i++) {
                Score score = objective.getScore(ENTRIES[i]);
                score.setScore(rows.size() - i);
                if (!rows.get(i).equals(score.customName())) {
                    score.customName(rows.get(i));
                }
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        boards.remove(e.getPlayer().getUniqueId());
    }
}
