package fr.blockox.niveaux;

import fr.blockox.gems.GemsModule;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** LE NIVEAU BLOCKOXIA (Meox, 01/12 : "un plugin pour les levels du joueur", comme le "LV" de Paladium sur la barre).
 * Un niveau de compte, pour tout le serveur : on gagne de l'XP Blockoxia en jouant (chaque minute, chaque quete du jour,
 * chaque serie de quetes) ; chaque niveau donne des gemmes, et certains paliers plus.
 * - AU HUB, la barre d'XP du jeu montre ce niveau et la progression. C'est un AFFICHAGE seulement (sendExperienceChange) :
 *   la vraie XP du joueur ne bouge pas (en Survie, elle sert aux enchantements : on n'y touche jamais).
 * - niveaux.yml : l'XP gagnee, l'XP par niveau, les recompenses (sans toucher au code).
 * - Regles de Mojang : un niveau se gagne en jouant, jamais en payant ; les gemmes n'achetent que du cosmetique. */
public final class NiveauxModule implements Listener, CommandExecutor {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x6FE07A, VIOLET = 0xB9A6FF;

    private final JavaPlugin plugin;
    private final GemsModule gems;
    private final File settingsFile;
    private final File dataFile;
    private final Map<UUID, Long> xp = new HashMap<>();
    private int base = 100;
    private int step = 25;
    private int perMinute = 1;
    private int perQuest = 40;
    private int perStreak = 60;
    private long gemsPerLevel = 10;
    private final Map<Integer, Long> milestones = new HashMap<>();
    private List<String> displayWorlds = List.of("hub");
    private boolean dirty;

    public NiveauxModule(JavaPlugin plugin, GemsModule gems) {
        this.plugin = plugin;
        this.gems = gems;
        this.settingsFile = new File(plugin.getDataFolder(), "niveaux.yml");
        this.dataFile = new File(plugin.getDataFolder(), "niveaux-joueurs.yml");
    }

    public void enable() {
        loadSettings();
        YamlConfiguration d = YamlConfiguration.loadConfiguration(dataFile);
        for (String k : d.getKeys(false)) {
            try {
                xp.put(UUID.fromString(k), d.getLong(k));
            } catch (IllegalArgumentException ignored) {
                // une ligne qui n'est pas un joueur : on l'ignore
            }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        if (plugin.getCommand("niveau") != null) {
            plugin.getCommand("niveau").setExecutor(this);
        }
        // une minute de jeu = un peu d'XP ; et la barre du hub est remise toutes les 2 secondes (le jeu la redessine
        // avec la vraie XP a chaque changement de monde ou de vie)
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                add(p, perMinute, null);
            }
        }, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                showBar(p);
            }
        }, 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (dirty) {
                save();
            }
        }, 1200L, 1200L);
        new NiveauHud(plugin, this).enable();           // notre barre "LVL", visible meme en creatif
    }

    /** {niveau, XP faite dans ce niveau, XP du niveau} (pour la barre NiveauHud). */
    long[] progress(UUID id) {
        return levelOf(xp.getOrDefault(id, 0L));
    }

    /** Ce joueur est-il dans un monde ou la barre de niveau s'affiche (le hub) ? */
    boolean showsBar(Player p) {
        String w = p.getWorld().getName();
        for (String prefix : displayWorlds) {
            if (w.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    public void disable() {
        if (dirty) {
            save();
        }
    }

    private static Component text(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    private void loadSettings() {
        if (!settingsFile.exists()) {
            try {
                Files.createDirectories(settingsFile.getParentFile().toPath());
                Files.writeString(settingsFile.toPath(), DEFAULTS, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().warning("niveaux.yml non cree : " + e.getMessage());
            }
        }
        YamlConfiguration s = YamlConfiguration.loadConfiguration(settingsFile);
        base = Math.max(10, s.getInt("xp-par-niveau.depart", 100));
        step = Math.max(0, s.getInt("xp-par-niveau.en-plus-a-chaque-niveau", 25));
        perMinute = s.getInt("xp-gagnee.minute-de-jeu", 1);
        perQuest = s.getInt("xp-gagnee.quete-du-jour", 40);
        perStreak = s.getInt("xp-gagnee.serie-de-quetes", 60);
        gemsPerLevel = s.getLong("recompenses.gemmes-par-niveau", 10);
        ConfigurationSection m = s.getConfigurationSection("recompenses.paliers");
        if (m != null) {
            for (String k : m.getKeys(false)) {
                try {
                    milestones.put(Integer.parseInt(k), m.getLong(k));
                } catch (NumberFormatException ignored) {
                    plugin.getLogger().warning("niveaux.yml : palier illisible " + k);
                }
            }
        }
        displayWorlds = s.getStringList("barre-dans-les-mondes");
        if (displayWorlds.isEmpty()) {
            displayWorlds = List.of("hub");
        }
    }

    private void save() {
        YamlConfiguration d = new YamlConfiguration();
        for (Map.Entry<UUID, Long> e : xp.entrySet()) {
            d.set(e.getKey().toString(), e.getValue());
        }
        try {
            d.save(dataFile);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("niveaux-joueurs.yml non sauvegarde : " + e.getMessage());
        }
    }

    // ---------- le calcul : XP totale -> niveau ----------

    /** L'XP pour passer du niveau n au niveau n + 1. */
    private long need(int level) {
        return base + (long) step * level;
    }

    /** {niveau, XP deja faite dans ce niveau, XP du niveau} pour une XP totale. On COMMENCE au niveau 1 (01/12) : le
     * jeu n'ecrit jamais "LVL 0" au-dessus de la barre (il cache le niveau 0), un nouveau joueur ne verrait rien. */
    private long[] levelOf(long total) {
        int level = 1;
        long rest = total;
        while (rest >= need(level - 1)) {
            rest -= need(level - 1);
            level++;
        }
        return new long[]{level, rest, need(level - 1)};
    }

    public int level(UUID id) {
        return (int) levelOf(xp.getOrDefault(id, 0L))[0];
    }

    /** Pour la quete du jour et la serie (QuetesModule). */
    public void questDone(Player p) {
        add(p, perQuest, "quête réussie");
    }

    public void streakDone(Player p) {
        add(p, perStreak, "série de quêtes");
    }

    private void add(Player p, long amount, String why) {
        if (amount <= 0) {
            return;
        }
        UUID id = p.getUniqueId();
        long before = xp.getOrDefault(id, 0L);
        int oldLevel = (int) levelOf(before)[0];
        xp.put(id, before + amount);
        dirty = true;
        int newLevel = (int) levelOf(before + amount)[0];
        if (why != null) {
            NiveauHud.pause(p, 2500);
            p.sendActionBar(text("+" + amount + " XP Blockoxia", GREEN).append(text("  (" + why + ")", GRAY)));
        }
        for (int lv = oldLevel + 1; lv <= newLevel; lv++) {
            levelUp(p, lv);
        }
        showBar(p);
    }

    private void levelUp(Player p, int lv) {
        long reward = gemsPerLevel + milestones.getOrDefault(lv, 0L);
        if (reward > 0) {
            gems.change(p, reward, "niveau " + lv);
        }
        p.showTitle(Title.title(text("NIVEAU " + lv, GOLD).decorate(TextDecoration.BOLD),
                text("+" + reward + " gemmes", VIOLET),
                Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(2), Duration.ofMillis(500))));
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.2f);
        p.sendMessage(text("★ Niveau " + lv + " ! ", GOLD).append(text("+" + reward + " gemmes", VIOLET))
                .append(milestones.containsKey(lv) ? text("  (palier !)", GREEN) : Component.empty()));
    }

    /** Au hub, la barre d'XP du jeu est VIDEE (affichage seulement) : notre barre (NiveauHud) se dessine par-dessus.
     * Sinon on verrait deux niveaux l'un sur l'autre. La vraie XP du joueur ne bouge pas. */
    private void showBar(Player p) {
        if (showsBar(p)) {
            p.sendExperienceChange(0f, 0);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> showBar(e.getPlayer()), 20L);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) {
                return;
            }
            boolean shown = false;
            for (String prefix : displayWorlds) {
                shown |= p.getWorld().getName().startsWith(prefix);
            }
            if (shown) {
                showBar(p);
            } else {
                p.sendExperienceChange(p.getExp(), p.getLevel());     // hors du hub : la vraie XP revient
            }
        }, 10L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Seul un joueur a un niveau.");
            return true;
        }
        // /niveau barre F|E|D : changer le style de sa barre de niveau (les 3 maquettes choisies par Meox, 01/12)
        if (args.length >= 1 && args[0].equalsIgnoreCase("barre")) {
            if (args.length >= 2 && NiveauHud.setStyle(p, args[1])) {
                p.sendMessage(text("Barre de niveau : style " + args[1].toUpperCase() + ".", GREEN));
            } else {
                p.sendMessage(text("Les styles : /niveau barre F, /niveau barre E ou /niveau barre D", GRAY));
            }
            return true;
        }
        long[] l = levelOf(xp.getOrDefault(p.getUniqueId(), 0L));
        int next = (int) l[0] + 1;
        p.sendMessage(text("★ Niveau Blockoxia : ", GOLD).append(text(String.valueOf(l[0]), WHITE).decorate(TextDecoration.BOLD)));
        p.sendMessage(text("  " + l[1] + " / " + l[2] + " XP avant le niveau " + next, GRAY));
        p.sendMessage(text("  Au niveau " + next + " : +" + (gemsPerLevel + milestones.getOrDefault(next, 0L)) + " gemmes", VIOLET));
        p.sendMessage(text("  On gagne de l'XP en jouant, avec les quêtes du jour (/quetes) et les séries.", GRAY));
        return true;
    }

    private static final String DEFAULTS = """
            # Le NIVEAU BLOCKOXIA : un niveau de compte pour tout le serveur, gagne en jouant (jamais en payant).
            # Au hub, la barre d'XP du jeu le montre (affichage seulement : la vraie XP, celle des enchantements, ne bouge pas).
            # Apres un changement : redemarrer le serveur (jamais /reload).
            xp-gagnee:
              minute-de-jeu: 1
              quete-du-jour: 40
              serie-de-quetes: 60
            # on commence au niveau 1 ; l'XP pour monter : 100 pour passer au niveau 2, puis 25 de plus a chaque
            # niveau (125, 150, ...)
            xp-par-niveau:
              depart: 100
              en-plus-a-chaque-niveau: 25
            recompenses:
              gemmes-par-niveau: 10
              # en plus, a certains niveaux
              paliers:
                5: 40
                10: 100
                20: 200
                30: 300
                50: 500
            # les mondes ou la barre d'XP montre le niveau Blockoxia (le debut du nom)
            barre-dans-les-mondes: [hub, prison]
            """;
}
