package fr.blockox.staff;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/** Ecrit la sante du serveur (TPS, MSPT, joueurs) dans plugins/Blockoxia/perf.json toutes les 5 secondes.
 * Pourquoi : la Console de Meox affiche ces chiffres dans son tableau de bord (Meox, 02/12 : les graphes du
 * "Cockpit"). Demander "tps" dans la console du serveur toutes les 5 s remplirait le journal ; un petit fichier non.
 * Les chiffres sont lus sur le fil du serveur, le fichier est ecrit a cote (jamais sur le fil du serveur). */
public final class PerfFile {
    private static final long PERIOD_TICKS = 100;   // 5 secondes

    private final JavaPlugin plugin;

    public PerfFile(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        Path target = plugin.getDataFolder().toPath().resolve("perf.json");
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            double tps = Math.min(20.0, Bukkit.getTPS()[0]);
            double mspt = Bukkit.getAverageTickTime();
            int players = Bukkit.getOnlinePlayers().size();
            String json = String.format(Locale.ROOT, "{\"tps\": %.2f, \"mspt\": %.2f, \"players\": %d, \"t\": %d}",
                    tps, mspt, players, System.currentTimeMillis() / 1000);
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(target, json));
        }, PERIOD_TICKS, PERIOD_TICKS);
    }

    private void write(Path target, String json) {
        try {
            Files.createDirectories(target.getParent());
            // ecrit a cote puis remplace : la console ne lit jamais un fichier a moitie ecrit
            Path tmp = target.resolveSibling("perf.json.tmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ignored) {
            // pas grave : la console affichera "—" ; on reessaie dans 5 secondes
        }
    }
}
