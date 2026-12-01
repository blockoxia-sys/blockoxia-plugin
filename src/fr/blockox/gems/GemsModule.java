package fr.blockox.gems;

import fr.blockox.Site;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Les GEMMES, la monnaie premium de Blockoxia. Elles s'achetent sur le site (Tebex lance "gemmes donner <pseudo> <n>")
 * et se depensent en jeu en COSMETIQUES. Regles de Mojang (usage guidelines, lues le 30/11/2026) : aucune valeur
 * reelle, jamais revendues ni echangees contre de l'argent, jamais transferees vers un autre serveur, rien qui rende
 * plus fort. Chaque mouvement est ecrit dans gems-historique.log (Mojang demande un historique pour qui paie). */
public final class GemsModule implements TabExecutor {
    /** L'image de la gemme dans la police du pack (construire_pack.py : GEM). */
    public static final char GLYPH = '';
    private static final int VIOLET = 0xB9A6FF, CYAN = 0x6EF4FF, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6;
    private static final String ADMIN = "blockoxia.gems.admin";
    private final JavaPlugin plugin;
    private final File file, history;
    private final Map<UUID, Long> balances = new ConcurrentHashMap<>();

    public GemsModule(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "gems.yml");
        this.history = new File(plugin.getDataFolder(), "gems-historique.log");
    }

    public void enable() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        for (String key : data.getKeys(false)) {
            try {
                balances.put(UUID.fromString(key), data.getLong(key));
            } catch (IllegalArgumentException ignored) {
                // une ligne abimee a la main : on l'ignore
            }
        }
        PluginCommand cmd = plugin.getCommand("gemmes");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
    }

    private void save() {
        YamlConfiguration data = new YamlConfiguration();
        balances.forEach((id, n) -> data.set(id.toString(), n));
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("gems.yml non sauvegarde : " + e.getMessage());
        }
    }

    private void log(OfflinePlayer who, long delta, long after, String reason) {
        String line = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + " | " + who.getUniqueId() + " | "
                + who.getName() + " | " + (delta >= 0 ? "+" : "") + delta + " | solde " + after + " | " + reason + "\n";
        try (FileWriter out = new FileWriter(history, true)) {
            out.write(line);
        } catch (IOException e) {
            plugin.getLogger().warning("gems-historique.log non ecrit : " + e.getMessage());
        }
    }

    public long balance(UUID id) {
        return balances.getOrDefault(id, 0L);
    }

    /** Ajoute (ou retire si n < 0) des gemmes. Refuse de passer sous zero : rend false et ne touche a rien. */
    public synchronized boolean change(OfflinePlayer who, long n, String reason) {
        long after = balance(who.getUniqueId()) + n;
        if (after < 0) {
            return false;
        }
        balances.put(who.getUniqueId(), after);
        save();
        log(who, n, after, reason);
        Player online = who.getPlayer();
        if (online != null && n > 0) {
            online.sendMessage(icon().append(text(" +" + format(n) + " Gemmes", CYAN)).append(text("  (solde : " + format(after) + ")", GRAY)));
            online.playSound(online.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.6f);
        }
        return true;
    }

    public static String format(long n) {
        return String.format(Locale.FRANCE, "%,d", n).replace(' ', ' ').replace(' ', ' ');
    }

    /** La gemme en image, sans l'ombre du texte. */
    public static Component icon() {
        return Component.text(String.valueOf(GLYPH), NamedTextColor.WHITE).shadowColor(ShadowColor.none());
    }

    /** "<gemme> 1 250" : pour le tableau du hub, les menus. */
    public Component amount(UUID id) {
        return icon().append(text(" " + format(balance(id)), VIOLET));
    }

    private static Component text(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    // ---------- la commande ----------
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || !sender.hasPermission(ADMIN)) {
            if (sender instanceof Player p) {
                p.sendMessage(text("Tes Gemmes : ", WHITE).append(amount(p.getUniqueId())));
                p.sendMessage(text("Elles s'achètent sur ", GRAY).append(text(Site.NAME, 0xFFB320))
                        .append(text(" et servent aux cosmétiques.", GRAY)));
            }
            return true;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (args.length < 2) {
            sender.sendMessage("/" + label + " donner|retirer|voir <pseudo> [nombre]");
            return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
        if (target == null) {
            target = Bukkit.getOfflinePlayer(args[1]);
        }
        if (action.equals("voir")) {
            sender.sendMessage(args[1] + " : " + format(balance(target.getUniqueId())) + " Gemmes");
            return true;
        }
        long n;
        try {
            n = Long.parseLong(args.length > 2 ? args[2] : "x");
        } catch (NumberFormatException e) {
            sender.sendMessage("Le nombre de gemmes n'est pas un nombre.");
            return true;
        }
        if (n <= 0 || n > 1_000_000) {
            sender.sendMessage("Entre 1 et 1 000 000 gemmes.");
            return true;
        }
        String why = (sender instanceof Player ? "par " + sender.getName() : "console/boutique")
                + (args.length > 3 ? " : " + String.join(" ", List.of(args).subList(3, args.length)) : "");
        switch (action) {
            case "donner" -> {
                change(target, n, "don " + why);
                sender.sendMessage(format(n) + " gemmes données à " + args[1] + " (solde " + format(balance(target.getUniqueId())) + ").");
            }
            case "retirer" -> sender.sendMessage(change(target, -n, "retrait " + why)
                    ? format(n) + " gemmes retirées à " + args[1] + "."
                    : args[1] + " n'a pas assez de gemmes (" + format(balance(target.getUniqueId())) + ").");
            default -> sender.sendMessage("/" + label + " donner|retirer|voir <pseudo> [nombre]");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission(ADMIN)) {
            return out;
        }
        if (args.length == 1) {
            for (String s : List.of("donner", "retirer", "voir")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
        } else if (args.length == 2) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(p.getName());
                }
            }
        }
        return out;
    }
}
