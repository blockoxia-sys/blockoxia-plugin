package fr.blockox.vote;

import fr.blockox.Site;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/** LES VOTES (Meox, 02/12 : "il faut le systeme de vote ; comment on sait qu'un joueur a vote ?").
 * Comment on le sait : le joueur vote sur un SITE DE CLASSEMENT (serveur-minecraft.com, top-serveurs.net...). Le site
 * PREVIENT LUI-MEME le serveur, avec le protocole standard "Votifier" : il envoie le pseudo au plugin NuVotifier (un
 * port du serveur, 8192, ouvert par un tunnel playit TCP ; la cle de NuVotifier est collee sur chaque site).
 * NuVotifier lance un evenement ; ce module l'ecoute PAR SON NOM (pas besoin de NuVotifier pour compiler, et rien ne
 * casse s'il manque), puis :
 * - donne la recompense (vote.yml : des commandes, par defaut la cle de vote de la Prison de Matheo) ; si le joueur
 *   n'est pas connecte, elle l'attend (donnee a sa prochaine connexion) ;
 * - compte les votes du MOIS de chaque joueur (/vote top) ;
 * - lance la VOTE PARTY tous les N votes du serveur (vote.yml) ;
 * - ecrit votes.json (le top du mois, la vote party) pour la page du site.
 * /vote : les liens des sites (cliquables), tes votes du mois, la vote party. /voteadmin test <joueur> : un faux vote. */
public final class VoteModule implements Listener, CommandExecutor {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x6FE07A, PINK = 0xFF5C8A;
    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final String DEFAULTS = """
            # LES VOTES (le module vote du plugin Blockoxia). Apres un changement : redemarrer le serveur (jamais /reload).
            # Les sites de classement : le bouton de /vote et de la page blockoxia.com/vote. A remplir le jour ou le
            # serveur y est inscrit (le lien de NOTRE page de vote sur chaque site).
            sites:
              - nom: "serveur-minecraft.com"
                lien: "https://serveur-minecraft.com/"
              - nom: "serveurs-minecraft.org"
                lien: "https://www.serveurs-minecraft.org/"
              - nom: "top-serveurs.net"
                lien: "https://top-serveurs.net/minecraft"
              - nom: "serveur-prive.net"
                lien: "https://serveur-prive.net/minecraft"
            # ce que donne UN vote : des commandes lancees par la console ({joueur} = son pseudo)
            # (a decider a deux ; par defaut : la cle de vote de la Prison)
            recompense:
              message: "Merci pour ton vote ! Tu reçois une clé de vote (/cles)."
              commandes:
                - "prisonadmin cle {joueur} vote 1"
            # la VOTE PARTY : tous les N votes du serveur, tous les joueurs connectes gagnent
            vote-party:
              votes: 50
              commandes:
                - "prisonadmin voteparty"
            # securite : un meme joueur sur un meme site compte au plus une fois par ... heures (les sites le bloquent deja)
            delai-heures: 20
            """;

    private record VoteSite(String name, String link) {
    }

    private static final class Voter {
        String name;
        int month;
        int total;
        int pending;
        final Map<String, Long> last = new HashMap<>();
    }

    private final JavaPlugin plugin;
    private final File settingsFile;
    private final File dataFile;
    private final File jsonFile;
    private final List<VoteSite> sites = new ArrayList<>();
    private final List<String> rewardCommands = new ArrayList<>();
    private final List<String> partyCommands = new ArrayList<>();
    private final Map<UUID, Voter> voters = new LinkedHashMap<>();
    private String rewardMessage = "Merci pour ton vote !";
    private int partyGoal = 50;
    private long delayMillis = 20L * 3600_000L;
    private String month = currentMonth();
    private int monthTotal;
    private int party;
    private boolean votifier;

    public VoteModule(JavaPlugin plugin) {
        this.plugin = plugin;
        this.settingsFile = new File(plugin.getDataFolder(), "vote.yml");
        this.dataFile = new File(plugin.getDataFolder(), "votes-joueurs.yml");
        this.jsonFile = new File(plugin.getDataFolder(), "votes.json");
    }

    public void enable() {
        loadSettings();
        loadData();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (String name : List.of("vote", "voteadmin")) {
            PluginCommand cmd = plugin.getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(this);
            }
        }
        // NuVotifier demarre apres nous (nous chargeons avant les mondes) : on s'y branche une fois le serveur pret
        Bukkit.getScheduler().runTask(plugin, this::hookVotifier);
        writeJson();
    }

    public void disable() {
        saveData();
    }

    private static String currentMonth() {
        LocalDate d = LocalDate.now(PARIS);
        return String.format(Locale.ROOT, "%04d-%02d", d.getYear(), d.getMonthValue());
    }

    private static Component text(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    // ---------- reglages et donnees ----------

    private void loadSettings() {
        if (!settingsFile.exists()) {
            try {
                Files.createDirectories(settingsFile.getParentFile().toPath());
                Files.writeString(settingsFile.toPath(), DEFAULTS, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().warning("vote.yml non cree : " + e.getMessage());
            }
        }
        YamlConfiguration s = YamlConfiguration.loadConfiguration(settingsFile);
        for (Map<?, ?> m : s.getMapList("sites")) {
            Object n = m.get("nom"), l = m.get("lien");
            if (n != null && l != null) {
                sites.add(new VoteSite(n.toString(), l.toString()));
            }
        }
        rewardMessage = s.getString("recompense.message", rewardMessage);
        rewardCommands.addAll(s.getStringList("recompense.commandes"));
        partyGoal = Math.max(1, s.getInt("vote-party.votes", 50));
        partyCommands.addAll(s.getStringList("vote-party.commandes"));
        delayMillis = Math.max(0, s.getLong("delai-heures", 20)) * 3600_000L;
    }

    private void loadData() {
        YamlConfiguration d = YamlConfiguration.loadConfiguration(dataFile);
        String savedMonth = d.getString("mois", month);
        monthTotal = d.getInt("total-mois", 0);
        party = d.getInt("vote-party", 0);
        ConfigurationSection js = d.getConfigurationSection("joueurs");
        if (js != null) {
            for (String key : js.getKeys(false)) {
                try {
                    Voter v = new Voter();
                    v.name = js.getString(key + ".nom", "?");
                    v.month = js.getInt(key + ".mois", 0);
                    v.total = js.getInt(key + ".total", 0);
                    v.pending = js.getInt(key + ".en-attente", 0);
                    ConfigurationSection last = js.getConfigurationSection(key + ".dernier");
                    if (last != null) {
                        for (String site : last.getKeys(false)) {
                            v.last.put(site, last.getLong(site));
                        }
                    }
                    voters.put(UUID.fromString(key), v);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("votes-joueurs.yml : ligne illisible " + key);
                }
            }
        }
        if (!savedMonth.equals(month)) {
            newMonth();
        }
    }

    /** Un nouveau mois : les compteurs du mois repartent a zero (le total de chacun reste). */
    private void newMonth() {
        monthTotal = 0;
        for (Voter v : voters.values()) {
            v.month = 0;
        }
    }

    private void saveData() {
        YamlConfiguration d = new YamlConfiguration();
        d.set("mois", month);
        d.set("total-mois", monthTotal);
        d.set("vote-party", party);
        for (Map.Entry<UUID, Voter> e : voters.entrySet()) {
            String k = "joueurs." + e.getKey();
            Voter v = e.getValue();
            d.set(k + ".nom", v.name);
            d.set(k + ".mois", v.month);
            d.set(k + ".total", v.total);
            d.set(k + ".en-attente", v.pending);
            for (Map.Entry<String, Long> l : v.last.entrySet()) {
                d.set(k + ".dernier." + l.getKey().replace('.', '_'), l.getValue());
            }
        }
        try {
            d.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("votes-joueurs.yml non sauvegarde : " + e.getMessage());
        }
    }

    // ---------- NuVotifier ----------

    @SuppressWarnings("unchecked")
    private void hookVotifier() {
        Plugin nv = Bukkit.getPluginManager().getPlugin("Votifier");
        if (nv == null) {
            nv = Bukkit.getPluginManager().getPlugin("NuVotifier");
        }
        if (nv == null) {
            plugin.getLogger().warning("Votes : NuVotifier n'est pas installe : les sites de vote ne peuvent pas"
                    + " prevenir le serveur (/voteadmin test marche quand meme)");
            return;
        }
        try {
            Class<? extends Event> cls = (Class<? extends Event>) Class.forName(
                    "com.vexsoftware.votifier.model.VotifierEvent", true, nv.getClass().getClassLoader());
            Bukkit.getPluginManager().registerEvent(cls, this, EventPriority.NORMAL, (listener, ev) -> {
                if (!cls.isInstance(ev)) {
                    return;
                }
                try {
                    Object vote = ev.getClass().getMethod("getVote").invoke(ev);
                    String user = String.valueOf(vote.getClass().getMethod("getUsername").invoke(vote));
                    String site = String.valueOf(vote.getClass().getMethod("getServiceName").invoke(vote));
                    // l'evenement peut arriver hors du fil principal : on traite le vote sur le fil du serveur
                    Bukkit.getScheduler().runTask(plugin, () -> receive(user, site));
                } catch (ReflectiveOperationException e) {
                    plugin.getLogger().warning("Votes : vote illisible : " + e);
                }
            }, plugin);
            votifier = true;
            plugin.getLogger().info("Votes : branche sur NuVotifier");
        } catch (ClassNotFoundException | ClassCastException e) {
            plugin.getLogger().warning("Votes : NuVotifier trouve mais pas son evenement : " + e);
        }
    }

    // ---------- un vote arrive ----------

    private void receive(String user, String site) {
        if (user == null || user.isBlank() || !user.matches("[A-Za-z0-9_]{2,16}")) {
            plugin.getLogger().info("Votes : pseudo refuse (" + user + ", " + site + ")");
            return;
        }
        if (!month.equals(currentMonth())) {
            month = currentMonth();
            newMonth();
        }
        // un joueur deja venu sur le serveur (sinon on ne connait pas son compte : pas de recherche chez Mojang, qui
        // bloquerait le serveur)
        Player online = Bukkit.getPlayerExact(user);
        OfflinePlayer o = online != null ? online : Bukkit.getOfflinePlayerIfCached(user);
        if (o == null) {
            plugin.getLogger().info("Votes : " + user + " n'est jamais venu sur le serveur (vote ignore, " + site + ")");
            return;
        }
        Voter v = voters.computeIfAbsent(o.getUniqueId(), k -> new Voter());
        v.name = o.getName() != null ? o.getName() : user;
        long now = System.currentTimeMillis();
        String siteKey = site == null ? "?" : site.toLowerCase(Locale.ROOT).replace('.', '_');
        Long before = v.last.get(siteKey);
        if (before != null && now - before < delayMillis) {
            plugin.getLogger().info("Votes : " + user + " a deja vote sur " + site + " (ignore)");
            return;
        }
        v.last.put(siteKey, now);
        v.month++;
        v.total++;
        monthTotal++;
        party++;
        plugin.getLogger().info("Votes : " + v.name + " a vote (" + site + ") - " + v.month + " ce mois");
        Player p = o.getPlayer();
        if (p != null) {
            reward(p);
        } else {
            v.pending++;
        }
        Bukkit.broadcast(text("★ ", GOLD).append(text(v.name, WHITE).decorate(TextDecoration.BOLD))
                .append(text(" a voté pour le serveur ! ", GOLD)).append(text("/vote", WHITE)
                        .clickEvent(ClickEvent.runCommand("/vote"))
                        .hoverEvent(HoverEvent.showText(text("Voter aussi", GRAY)))));
        if (party >= partyGoal) {
            party = 0;
            Bukkit.broadcast(text("★ VOTE PARTY ! ", PINK).decorate(TextDecoration.BOLD)
                    .append(text(partyGoal + " votes : tout le monde gagne !", GOLD)));
            for (Player all : Bukkit.getOnlinePlayers()) {
                all.playSound(all.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
            }
            for (String c : partyCommands) {
                run(c, null);
            }
        }
        saveData();
        writeJson();
    }

    private void reward(Player p) {
        p.sendMessage(text(rewardMessage, GREEN));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        for (String c : rewardCommands) {
            run(c, p.getName());
        }
    }

    private void run(String command, String player) {
        String c = player == null ? command : command.replace("{joueur}", player);
        try {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.startsWith("/") ? c.substring(1) : c);
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Votes : la commande « " + c + " » a echoue : " + e.getMessage());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Voter v = voters.get(e.getPlayer().getUniqueId());
        if (v == null || v.pending <= 0) {
            return;
        }
        int n = v.pending;
        v.pending = 0;
        Player p = e.getPlayer();
        // un peu apres l'arrivee : le joueur voit le message (et les autres modules ont charge ses donnees)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) {
                v.pending += n;
                return;
            }
            for (int i = 0; i < n; i++) {
                reward(p);
            }
            saveData();
        }, 60L);
    }

    // ---------- pour le site : votes.json ----------

    private List<Voter> top(int n) {
        List<Voter> list = new ArrayList<>();
        for (Voter v : voters.values()) {
            if (v.month > 0) {
                list.add(v);
            }
        }
        list.sort((a, b) -> Integer.compare(b.month, a.month));
        return list.subList(0, Math.min(n, list.size()));
    }

    private void writeJson() {
        StringBuilder sb = new StringBuilder("{\"mois\":\"").append(month).append("\",\"total\":").append(monthTotal)
                .append(",\"party\":").append(party).append(",\"partyGoal\":").append(partyGoal).append(",\"top\":[");
        List<Voter> t = top(10);
        for (int i = 0; i < t.size(); i++) {
            sb.append(i > 0 ? "," : "").append("{\"nom\":\"").append(t.get(i).name.replaceAll("[^A-Za-z0-9_]", ""))
                    .append("\",\"votes\":").append(t.get(i).month).append('}');
        }
        sb.append("],\"t\":").append(System.currentTimeMillis() / 1000).append('}');
        String json = sb.toString();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                File tmp = new File(jsonFile.getPath() + ".tmp");
                Files.writeString(tmp.toPath(), json, StandardCharsets.UTF_8);
                Files.move(tmp.toPath(), jsonFile.toPath(), StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                plugin.getLogger().warning("votes.json non ecrit : " + e.getMessage());
            }
        });
    }

    // ---------- les commandes ----------

    @Override
    public boolean onCommand(CommandSender s, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("voteadmin")) {
            if (args.length >= 2 && args[0].equalsIgnoreCase("test")) {
                receive(args[1], args.length >= 3 ? args[2] : "test");
                s.sendMessage("Faux vote envoye pour " + args[1] + ". Vote party : " + party + "/" + partyGoal);
            } else {
                s.sendMessage("/voteadmin test <joueur> [site]  (NuVotifier : " + (votifier ? "branche" : "absent") + ")");
            }
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("top")) {
            s.sendMessage(text("Les meilleurs voteurs du mois", GOLD).decorate(TextDecoration.BOLD));
            List<Voter> t = top(10);
            if (t.isEmpty()) {
                s.sendMessage(text("Personne n'a encore voté ce mois-ci. Sois le premier ! /vote", GRAY));
            }
            for (int i = 0; i < t.size(); i++) {
                s.sendMessage(text((i + 1) + ". ", GOLD).append(text(t.get(i).name, WHITE))
                        .append(text(" : " + t.get(i).month + " vote" + (t.get(i).month > 1 ? "s" : ""), GRAY)));
            }
            return true;
        }
        s.sendMessage(text("Vote pour Blockoxia !", GOLD).decorate(TextDecoration.BOLD)
                .append(text("  Chaque vote = une récompense.", GRAY)));
        for (VoteSite site : sites) {
            s.sendMessage(text("  ▸ ", GOLD).append(text(site.name(), WHITE).decorate(TextDecoration.UNDERLINED)
                    .clickEvent(ClickEvent.openUrl(site.link()))
                    .hoverEvent(HoverEvent.showText(text("Clic : ouvrir le site de vote", GRAY)))));
        }
        if (s instanceof Player p) {
            Voter v = voters.get(p.getUniqueId());
            int mine = v == null ? 0 : v.month;
            s.sendMessage(text("Tes votes ce mois : ", GRAY).append(text(String.valueOf(mine), WHITE)));
        }
        s.sendMessage(text("Vote party : ", GRAY).append(text(party + "/" + partyGoal, PINK))
                .append(text("  ·  Tout sur ", GRAY)).append(text(Site.NAME + "/vote", GOLD)
                        .clickEvent(ClickEvent.openUrl(Site.URL + "vote"))));
        return true;
    }
}
