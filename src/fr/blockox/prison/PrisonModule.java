package fr.blockox.prison;

import fr.blockox.gems.GemsModule;
import fr.blockox.grades.GradesModule;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;

/** LA PRISON, « Les Mines Rouges » (decidee par Matheo et Meox le 01/12, details dans docs/prison_a_remplir.xlsx).
 * Le Directeur Corindon accuse le joueur d'avoir vole une emeraude rouge : il mine, vend, et rachete sa liberte rang
 * apres rang (A a Z), puis recommence en prestige.
 * Etape 1 (ce fichier et ses voisins) : le monde, les mines qui se remplissent, les dollars, /vendre, les rangs.
 * A venir : la pioche et ses ameliorations, le prestige et les reliques, les caisses, les cellules, la mine PvP, les pets.
 * Regles de Mojang : tout ce qui sert a progresser (dollars, tokens, cles...) se gagne en jouant ; jamais
 * vendu contre des euros ni des gemmes. */
public final class PrisonModule implements TabExecutor, Listener {
    private static final String TEST = "blockoxia.prison.test";
    private static final int GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GOLD = 0xFFB320, GREEN = 0x55E08A, RED = 0xFF6A6A;

    private final JavaPlugin plugin;
    private final GradesModule grades;
    private final GemsModule gems;
    private final PrisonReglages reglages;
    private final PrisonJoueurs joueurs;
    private final PrisonMines mines;
    private final PrisonPioche pioche;
    private final PrisonRecolte recolte;
    private final PrisonPrestige prestiges;
    private final PrisonCaisses caisses;
    private final PrisonSocial social;
    private final PrisonEchange echange;
    private final PrisonPvp pvp;
    private final PrisonCellules cellules;
    private final PrisonPets pets;
    private final PrisonAfk afk;
    private final PrisonDidacticiel didacticiel;

    public PrisonModule(JavaPlugin plugin, GradesModule grades, GemsModule gems) {
        this.plugin = plugin;
        this.grades = grades;
        this.gems = gems;
        this.reglages = new PrisonReglages(plugin);
        this.joueurs = new PrisonJoueurs(plugin);
        this.recolte = new PrisonRecolte(reglages, joueurs, gems);
        this.mines = new PrisonMines(plugin, reglages, joueurs, recolte);
        this.recolte.mines(mines);
        this.pioche = new PrisonPioche(plugin, reglages, joueurs);
        this.prestiges = new PrisonPrestige(plugin, reglages, joueurs);
        this.caisses = new PrisonCaisses(plugin, reglages, joueurs);
        this.recolte.caisses(caisses);
        this.social = new PrisonSocial(reglages, joueurs);
        this.echange = new PrisonEchange(plugin, reglages, pioche);
        this.pvp = new PrisonPvp(plugin, reglages, joueurs, mines);
        this.cellules = new PrisonCellules(plugin, reglages, joueurs);
        this.mines.cellules(cellules);
        this.pets = new PrisonPets(plugin, reglages, joueurs);
        this.caisses.pets(pets);
        this.afk = new PrisonAfk(plugin, reglages, joueurs);
        this.didacticiel = new PrisonDidacticiel(plugin, reglages, joueurs);
    }

    public void enable() {
        reglages.charger();
        joueurs.charger();
        mines.enable();
        pioche.enable();
        prestiges.enable();
        caisses.enable();
        echange.enable();
        pvp.enable();
        cellules.enable();
        pets.enable();
        afk.enable();
        didacticiel.enable();
        new PrisonTableau(plugin, reglages, joueurs, mines, recolte, caisses, grades, gems).enable();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (String name : List.of("prison", "mines", "pioche", "vendre", "rankup", "rankupmax", "prestige", "reliques", "cles", "storage", "payer", "baltop",
                "classement", "echange", "pvp", "cellule", "pets", "afk", "argent",
                "prisonadmin")) {
            PluginCommand cmd = plugin.getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(this);
                cmd.setTabCompleter(this);
            }
        }
        Bukkit.getScheduler().runTaskTimer(plugin, joueurs::sauver, 1200L, 1200L);
        // toujours le jour (decision Q7) : on remet midi toutes les 30 s plutot que la regle du jeu (son nom a change en 26.x)
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            World w = Bukkit.getWorld(reglages.monde);
            if (w != null) {
                w.setTime(6000);
                w.setStorm(false);
                w.setThundering(false);
            }
        }, 100L, 600L);
    }

    public void disable() {
        joueurs.sauver();
        mines.disable();
        caisses.disable();
        echange.disable();
        pets.disable();
        afk.disable();
        didacticiel.disable();
    }

    private static Component c(String s, int color) {
        return Component.text(s, TextColor.color(color));
    }

    private boolean dansPrison(World w) {
        return w != null && w.getName().equals(reglages.monde);
    }

    private boolean peutEntrer(CommandSender s) {
        return reglages.ouverte || s.hasPermission(TEST) || s.hasPermission(PrisonMines.ADMIN);
    }

    // ---------- les regles du monde (decisions Q5, Q6, Q8) ----------
    @EventHandler(ignoreCancelled = true)
    public void onFaim(FoodLevelChangeEvent e) {
        if (dansPrison(e.getEntity().getWorld())) {
            e.setCancelled(true);
            e.getEntity().setFoodLevel(20);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDegats(EntityDamageEvent e) {
        // pas de degats (chute, lave...), SAUF les coups entre joueurs qui ont mise, dans la mine PvP (etape 5)
        if (e.getEntity() instanceof Player && dansPrison(e.getEntity().getWorld())) {
            if (e instanceof EntityDamageByEntityEvent ed && pvp.autorise(ed)) {
                return;
            }
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMonstre(CreatureSpawnEvent e) {
        CreatureSpawnEvent.SpawnReason r = e.getSpawnReason();
        // les PNJ et decors poses par le staff (commande, oeuf, plugin) restent permis
        if (dansPrison(e.getLocation().getWorld()) && r != CreatureSpawnEvent.SpawnReason.CUSTOM
                && r != CreatureSpawnEvent.SpawnReason.COMMAND && r != CreatureSpawnEvent.SpawnReason.SPAWNER_EGG) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPluie(WeatherChangeEvent e) {
        if (dansPrison(e.getWorld()) && e.toWeatherState()) {
            e.setCancelled(true);
        }
    }


    // ---------- monter de rang ----------
    /** Monte d'un rang si possible. annonce = message et effets (false pour /rankupmax, qui annonce a la fin). */
    private boolean rankup(Player p, boolean annonce) {
        PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
        if (f.rang >= reglages.rangs.size() - 1) {
            if (annonce) {
                p.sendMessage(c(reglages.texte("dernier-rang"), GOLD));
            }
            return false;
        }
        double prix = reglages.prixRang(f.rang, f.prestige);
        if (f.dollars < prix) {
            if (annonce) {
                p.sendMessage(c(reglages.texte("pas-assez", "manque", reglages.argent(prix - f.dollars),
                        "rang", reglages.nomRang(f.rang + 1)), RED));
            }
            return false;
        }
        f.dollars -= prix;
        f.rang++;
        // etape 3 : a chaque nouveau rang, sa relique de rang et une cle de rang
        prestiges.recompenseRang(p, annonce);
        joueurs.change();
        if (annonce) {
            feter(p, f.rang);
        }
        return true;
    }

    private void feter(Player p, int rang) {
        String nom = reglages.nomRang(rang);
        p.showTitle(Title.title(c(nom, GOLD).decorate(TextDecoration.BOLD), c("Nouveau rang !", WHITE),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
        p.sendMessage(c(reglages.texte("rankup", "rang", nom, "lettre", reglages.rangs.get(rang).lettre()), GREEN));
        // annonce dans la Prison seulement (decision Q45)
        World w = p.getWorld();
        for (Player autre : w.getPlayers()) {
            if (autre != p && dansPrison(w)) {
                autre.sendMessage(c(reglages.texte("rankup-annonce", "joueur", p.getName(), "rang", nom), GRAY));
            }
        }
    }

    // ---------- les commandes ----------
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName();
        if (cmd.equals("prisonadmin")) {
            return admin(sender, label, args);
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Seul un joueur peut faire ça.");
            return true;
        }
        if (!peutEntrer(p)) {
            p.sendMessage(c(reglages.texte("bientot"), GOLD));
            return true;
        }
        boolean ici = dansPrison(p.getWorld());
        switch (cmd) {
            case "prison" -> {
                // toujours le spawn de la Prison (Matheo, 01/12) ; le menu des mines, c'est /mine
                World w = Bukkit.getWorld(reglages.monde);
                if (w == null) {
                    p.sendMessage(c("Le monde de la Prison n'est pas chargé.", RED));
                } else {
                    p.teleport(w.getSpawnLocation().add(0.5, 0, 0.5));
                    p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.3f);
                    if (!ici) {
                        p.sendMessage(c(reglages.texte("arrivee"), GOLD));
                    }
                }
            }
            case "prestige" -> prestiges.demander(p);
            case "reliques" -> prestiges.ouvrirReliques(p);
            case "cles" -> caisses.ouvrirMenu(p);
            case "storage" -> caisses.ouvrirStockage(p);
            case "payer" -> social.payer(p, args);
            case "baltop" -> social.baltop(p);
            case "classement" -> social.classement(p, args);
            case "echange" -> echange.commande(p, args);
            case "pvp" -> pvp.commande(p);
            case "cellule" -> cellules.commande(p, args);
            case "pets" -> pets.ouvrir(p);
            case "afk" -> afk.commande(p);
            case "mines" -> {
                if (args.length > 0) {
                    allerMine(p, args[0]);
                } else {
                    mines.ouvrirMenu(p);
                }
            }
            case "pioche" -> {
                // rend la pioche si on ne l'a plus, puis le menu des ameliorations (aussi : Maj + clic droit)
                if (ici) {
                    pioche.verifier(p);
                    pioche.ouvrir(p);
                } else {
                    p.sendMessage(c("Ça marche seulement dans la Prison (/prison).", GRAY));
                }
            }
            case "argent" -> {
                PrisonJoueurs.Fiche f = joueurs.de(p.getUniqueId());
                p.sendMessage(c("Ton argent : ", WHITE).append(c(reglages.argent(f.dollars), GREEN)));
                p.sendMessage(c("Tokens : ", WHITE).append(c("● " + PrisonReglages.nombre(f.tokens), PrisonTableau.TOKEN)));
                p.sendMessage(c("Émeraudes rouges : ", WHITE)
                        .append(c("◆ " + PrisonReglages.nombre(gems.balance(p.getUniqueId())), PrisonTableau.EMERAUDE)));
                p.sendMessage(c("Essence : ", WHITE).append(c("✦ " + PrisonReglages.nombre(f.essence), PrisonTableau.ESSENCE)));
            }
            case "vendre", "rankup", "rankupmax" -> {
                if (!ici) {
                    p.sendMessage(c("Ça marche seulement dans la Prison (/prison).", GRAY));
                    return true;
                }
                if (cmd.equals("vendre")) {
                    recolte.vendre(p, args.length > 0 && args[0].equalsIgnoreCase("main"));
                } else if (cmd.equals("rankup")) {
                    rankup(p, true);
                } else {
                    int n = 0;
                    while (rankup(p, false)) {
                        n++;
                    }
                    if (n == 0) {
                        rankup(p, true);
                    } else {
                        feter(p, joueurs.de(p.getUniqueId()).rang);
                        prestiges.resumeRangs(p, n);
                    }
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** /mine c : va directement dans la mine C, si son rang le permet. */
    private void allerMine(Player p, String lettre) {
        int requis = reglages.indexRang(lettre);
        if (requis < 0) {
            p.sendMessage(c("Il n'y a pas de mine « " + lettre + " ». Les mines vont de A à Z.", RED));
            return;
        }
        if (requis > joueurs.de(p.getUniqueId()).rang) {
            p.sendMessage(c(reglages.texte("rang-trop-bas", "rang", reglages.nomRang(requis)), RED));
            return;
        }
        Mine m = mines.mines.get(reglages.rangs.get(requis).lettre());
        Location l = m == null ? null : mines.arrivee(m);
        if (l == null) {
            p.sendMessage(c(reglages.texte("mine-fermee"), GRAY));
            return;
        }
        p.teleport(l);
        p.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.3f);
    }

    private OfflinePlayer joueur(String nom) {
        OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(nom);
        return o != null ? o : Bukkit.getOfflinePlayer(nom);
    }

    private boolean admin(CommandSender s, String label, String[] args) {
        if (!s.hasPermission(PrisonMines.ADMIN)) {
            s.sendMessage("Commande réservée au staff.");
            return true;
        }
        String a = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (a) {
            case "argent" -> {
                // /prisonadmin argent <joueur> voir|donner|retirer|mettre [n] [dollars|tokens|essence]
                if (args.length < 3) {
                    s.sendMessage("/" + label + " argent <joueur> voir|donner|retirer|mettre [nombre] [dollars|tokens|essence]");
                    return true;
                }
                OfflinePlayer o = joueur(args[1]);
                PrisonJoueurs.Fiche f = joueurs.de(o.getUniqueId());
                double n;
                try {
                    n = args.length > 3 ? Double.parseDouble(args[3]) : 0;
                } catch (NumberFormatException e) {
                    s.sendMessage("Ce n'est pas un nombre.");
                    return true;
                }
                String monnaie = args.length > 4 ? args[4].toLowerCase(Locale.ROOT) : "dollars";
                double avant = switch (monnaie) {
                    case "tokens" -> f.tokens;
                    case "essence" -> f.essence;
                    default -> f.dollars;
                };
                double apres = switch (args[2].toLowerCase(Locale.ROOT)) {
                    case "donner" -> avant + n;
                    case "retirer" -> Math.max(0, avant - n);
                    case "mettre" -> Math.max(0, n);
                    default -> avant;
                };
                switch (monnaie) {
                    case "tokens" -> f.tokens = (long) apres;
                    case "essence" -> f.essence = (long) apres;
                    default -> f.dollars = apres;
                }
                if (!args[2].equalsIgnoreCase("voir")) {
                    joueurs.change();
                    joueurs.journal(o, monnaie + " " + args[2] + " " + n + " par " + s.getName() + " -> " + apres);
                }
                s.sendMessage(args[1] + " : " + reglages.argent(f.dollars) + ", " + f.tokens + " tokens, "
                        + f.essence + " essence");
            }
            case "spawn" -> {
                // le point d'arrivee de /prison : la ou se trouve le staff
                if (!(s instanceof Player p) || !dansPrison(p.getWorld())) {
                    s.sendMessage("Va à l'endroit voulu, dans le monde de la Prison, puis refais la commande.");
                    return true;
                }
                Location l = p.getLocation();
                p.getWorld().setSpawnLocation(l);
                s.sendMessage("Spawn de la Prison posé ici : " + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ());
            }
            case "rang" -> {
                // /prisonadmin rang <joueur> <lettre> [prestige]
                if (args.length < 3 || reglages.indexRang(args[2]) < 0) {
                    s.sendMessage("/" + label + " rang <joueur> <lettre A-Z> [prestige]");
                    return true;
                }
                OfflinePlayer o = joueur(args[1]);
                PrisonJoueurs.Fiche f = joueurs.de(o.getUniqueId());
                f.rang = reglages.indexRang(args[2]);
                if (args.length > 3) {
                    try {
                        f.prestige = Math.max(0, Integer.parseInt(args[3]));
                    } catch (NumberFormatException ignored) {
                        // on garde le prestige
                    }
                }
                joueurs.change();
                joueurs.journal(o, "rang " + reglages.nomRang(f.rang) + " P" + f.prestige + " par " + s.getName());
                s.sendMessage(args[1] + " : rang " + reglages.nomRang(f.rang) + ", prestige " + f.prestige);
            }
            case "remplir" -> {
                if (args.length < 2) {
                    s.sendMessage("/" + label + " remplir <lettre|tout>");
                    return true;
                }
                int n = 0;
                for (Mine m : mines.mines.values()) {
                    if (args[1].equalsIgnoreCase("tout") || m.lettre.equalsIgnoreCase(args[1])) {
                        mines.remplir(m);
                        n++;
                    }
                }
                s.sendMessage(n + " mine(s) en remplissage.");
            }
            case "afk" -> {
                // /prisonadmin afk creer : la zone AFK entre coin1 et coin2 (comme une mine), arrivee = ta position
                Location[] co = s instanceof Player p ? mines.coins.get(p.getUniqueId()) : null;
                if (!(s instanceof Player p) || co == null || co[0] == null || co[1] == null) {
                    s.sendMessage("Choisis /" + label + " mine coin1 et coin2, puis /" + label + " afk creer (en jeu).");
                    return true;
                }
                afk.creer(co[0], co[1], p.getLocation());
                s.sendMessage("Zone AFK créée. Les joueurs y vont avec /afk.");
            }
            case "afk-test" -> {
                World w = Bukkit.getWorld(reglages.monde);
                if (w == null) {
                    s.sendMessage("Monde « " + reglages.monde + " » introuvable.");
                    return true;
                }
                afk.salleDeTest(w, () -> {
                    s.sendMessage("Zone AFK construite, à l'écart (x -72 à -48, z -72 à -48) : /afk ou /warp afk");
                });
            }
            case "corindon" -> {
                if (!(s instanceof Player p)) {
                    s.sendMessage("En jeu seulement : le Directeur Corindon se pose là où tu es.");
                    return true;
                }
                didacticiel.deplacer(p.getLocation());
                s.sendMessage("Le Directeur Corindon est posé ici.");
            }
            case "didacticiel" -> {
                if (args.length < 2) {
                    s.sendMessage("/" + label + " didacticiel <joueur> : il refera le didacticiel en entrant dans la Prison");
                    return true;
                }
                didacticiel.recommencer(joueurs.de(joueur(args[1]).getUniqueId()));
                s.sendMessage(args[1] + " refera le didacticiel à sa prochaine entrée dans la Prison.");
            }
            case "pet" -> {
                // /prisonadmin pet <joueur connecte> <rarete> : pour tester
                Player cible = args.length > 2 ? Bukkit.getPlayerExact(args[1]) : null;
                if (cible == null || !reglages.raretesPet.containsKey(args[2].toLowerCase(Locale.ROOT))) {
                    s.sendMessage("/" + label + " pet <joueur connecté> <" + String.join("|", reglages.raretesPet.keySet()) + ">");
                    return true;
                }
                pets.donner(cible, args[2].toLowerCase(Locale.ROOT));
                joueurs.journal(cible, "pet " + args[2] + " par " + s.getName());
                s.sendMessage(cible.getName() + " : un pet " + args[2]);
            }
            case "caisse" -> {
                // /prisonadmin caisse poser <caisse> | retirer : sur le bloc regarde (il devient un coffre de l'Ender)
                if (!(s instanceof Player p)) {
                    s.sendMessage("En jeu seulement.");
                    return true;
                }
                Block b = p.getTargetBlockExact(10);
                String quoi = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
                if (b == null || !(quoi.equals("poser") || quoi.equals("retirer"))) {
                    p.sendMessage("Regarde un bloc, puis /" + label + " caisse poser <" + String.join("|", caisses.idsCaisses())
                            + "> ou /" + label + " caisse retirer");
                    return true;
                }
                if (quoi.equals("retirer")) {
                    p.sendMessage(caisses.retirer(b) ? "Caisse retirée (le bloc reste)." : "Ce bloc n'est pas une caisse.");
                } else if (args.length < 3 || !caisses.poser(b, args[2].toLowerCase(Locale.ROOT))) {
                    p.sendMessage("Caisses possibles : " + String.join(", ", caisses.idsCaisses()));
                } else {
                    p.sendMessage("Caisse « " + args[2] + " » posée.");
                }
            }
            case "lootbox" -> {
                // /prisonadmin lootbox <joueur connecte> <lootbox> [nombre] : pour tester
                Player cible = args.length > 2 ? Bukkit.getPlayerExact(args[1]) : null;
                String lb = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "";
                if (cible == null || !caisses.idsLootbox().contains(lb)) {
                    s.sendMessage("/" + label + " lootbox <joueur connecté> <" + String.join("|", caisses.idsLootbox()) + "> [nombre]");
                    return true;
                }
                int n = 1;
                try {
                    n = args.length > 3 ? Math.max(1, Integer.parseInt(args[3])) : 1;
                } catch (NumberFormatException ignored) {
                    // 1 par defaut
                }
                caisses.donnerLootbox(cible, lb, n);
                joueurs.journal(cible, "lootbox " + lb + " x" + n + " par " + s.getName());
                s.sendMessage(cible.getName() + " : +" + n + " " + lb);
            }
            case "caisses-test" -> {
                // l'espace des caisses de test, a cote du spawn de la Prison, et le warp « caisses »
                World w = Bukkit.getWorld(reglages.monde);
                if (w == null) {
                    s.sendMessage("Monde « " + reglages.monde + " » introuvable.");
                    return true;
                }
                for (int x = 0; x <= 20; x++) {
                    for (int z = -20; z <= -9; z++) {
                        w.getBlockAt(x, 120, z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
                    }
                }
                String[] ids = {"vote", "voteparty", "rankup", "prestige", "cosmetique"};
                for (int i = 0; i < ids.length; i++) {
                    caisses.poser(w.getBlockAt(4 + 3 * i, 121, -17), ids[i]);
                }
                // les warps sont ceux de HuskHomes (/warp) : le staff cree « caisses » sur place avec /setwarp caisses
                s.sendMessage("Espace des caisses construit (5 caisses). Warp : /setwarp caisses (HuskHomes), debout devant.");
            }
            case "cle" -> {
                // /prisonadmin cle <joueur> <caisse> [nombre] : le staff, ou le plugin de vote (vote, voteparty)
                if (args.length < 3) {
                    s.sendMessage("/" + label + " cle <joueur> <" + String.join("|", caisses.idsCaisses()) + "> [nombre]");
                    return true;
                }
                int n = 1;
                try {
                    n = args.length > 3 ? Integer.parseInt(args[3]) : 1;
                } catch (NumberFormatException ignored) {
                    // 1 par defaut
                }
                OfflinePlayer o = joueur(args[1]);
                if (!caisses.donnerCles(joueurs.de(o.getUniqueId()), args[2].toLowerCase(Locale.ROOT), n)) {
                    s.sendMessage("Caisse inconnue : " + args[2] + " (" + String.join(", ", caisses.idsCaisses()) + ")");
                    return true;
                }
                joueurs.journal(o, "cle " + args[2] + " x" + n + " par " + s.getName());
                Player en = o.getPlayer();
                if (en != null) {
                    en.sendMessage(c("Tu reçois " + n + " clé" + (n > 1 ? "s" : "") + " « " + reglages.caisses
                            .get(args[2].toLowerCase(Locale.ROOT)).nom() + " » ! (/cles)", GOLD));
                }
                s.sendMessage(args[1] + " : +" + n + " clé(s) " + args[2]);
            }
            case "voteparty" -> {
                // tous les joueurs connectes recoivent une cle de vote party (a lancer par le plugin de vote)
                int n = 0;
                for (Player en : Bukkit.getOnlinePlayers()) {
                    if (caisses.donnerCles(joueurs.de(en.getUniqueId()), "voteparty", 1)) {
                        en.sendMessage(c("VOTE PARTY ! Tu reçois une clé de vote party ! (/cles)", GOLD));
                        n++;
                    }
                }
                s.sendMessage("Vote party : " + n + " joueur(s) ont reçu une clé.");
            }
            case "mine" -> mine(s, label, args);
            case "reset" -> {
                // /prisonadmin reset <joueur> confirmer : toute la progression Prison a zero (pas les gemmes de la boutique)
                if (args.length < 3 || !args[2].equalsIgnoreCase("confirmer")) {
                    s.sendMessage("/" + label + " reset <joueur> confirmer  (efface argent, tokens, essence, rang, prestige, "
                            + "pioche et sac ; les gemmes restent)");
                    return true;
                }
                OfflinePlayer o = joueur(args[1]);
                joueurs.effacer(o.getUniqueId());
                joueurs.sauver();
                joueurs.journal(o, "progression Prison remise a zero par " + s.getName());
                Player en = o.getPlayer();
                if (en != null) {
                    pioche.reprendre(en);
                    en.sendMessage(c("Ta progression dans la Prison a été remise à zéro.", GOLD));
                }
                s.sendMessage("Progression Prison de " + args[1] + " remise à zéro.");
            }
            case "pioche" -> {
                // /prisonadmin pioche <joueur> <amelioration> <niveau> : pour tester un pouvoir sans tout acheter
                Player cible = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                int n;
                try {
                    n = args.length > 3 ? Integer.parseInt(args[3]) : -1;
                } catch (NumberFormatException e) {
                    n = -1;
                }
                if (cible == null || n < 0 || !pioche.fixer(cible, args[2], n)) {
                    s.sendMessage("/" + label + " pioche <joueur connecté> <" + String.join("|", reglages.ameliorations.keySet())
                            + "> <niveau>");
                    return true;
                }
                joueurs.journal(cible, "pioche " + args[2] + " = " + n + " par " + s.getName());
                s.sendMessage(cible.getName() + " : " + args[2] + " niveau " + n);
            }
            case "mines-test" -> {
                World w = Bukkit.getWorld(reglages.monde);
                if (w == null) {
                    s.sendMessage("Monde « " + reglages.monde + " » introuvable (mv create " + reglages.monde + " normal).");
                    return true;
                }
                int n = mines.minesDeTest(w, s);
                w.setSpawnLocation(new Location(w, 10, 121, -3));
                s.sendMessage(n + " mines de test en construction le long de x (y = 120, z = 0). Spawn du monde posé à côté de la mine A.");
            }
            case "recharger" -> {
                reglages.charger();
                s.sendMessage("prison.yml relu : " + reglages.rangs.size() + " rangs, " + reglages.types.size() + " mines, "
                        + reglages.prix.size() + " prix.");
            }
            default -> s.sendMessage("/" + label + " argent | rang | pioche | cle | lootbox | pet | caisse | caisses-test | afk | afk-test | corindon | didacticiel | voteparty | reset | remplir | mine | spawn | mines-test | recharger");
        }
        return true;
    }

    /** /prisonadmin mine coin1|coin2|creer <lettre>|arrivee <lettre>|supprimer <lettre>|liste */
    private void mine(CommandSender s, String label, String[] args) {
        String a = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (a.equals("liste")) {
            for (Mine m : mines.mines.values()) {
                s.sendMessage("Mine " + m.lettre + " : " + m.monde + " " + m.x1 + "," + m.y1 + "," + m.z1 + " -> " + m.x2 + ","
                        + m.y2 + "," + m.z2 + " (" + m.total() + " blocs, " + Math.round(m.partMinee() * 100) + " % miné)");
            }
            return;
        }
        if (!(s instanceof Player p)) {
            s.sendMessage("En jeu seulement.");
            return;
        }
        switch (a) {
            case "coin1", "coin2" -> {
                // le bloc regarde (a 10 blocs max), comme la hache de WorldEdit
                Block b = p.getTargetBlockExact(10);
                if (b == null) {
                    p.sendMessage("Regarde un bloc (à moins de 10 blocs).");
                    return;
                }
                Location[] c = mines.coins.computeIfAbsent(p.getUniqueId(), k -> new Location[2]);
                c[a.equals("coin1") ? 0 : 1] = b.getLocation();
                p.sendMessage(a + " : " + b.getX() + ", " + b.getY() + ", " + b.getZ());
            }
            case "creer" -> {
                Location[] c = mines.coins.get(p.getUniqueId());
                if (args.length < 3 || (reglages.indexRang(args[2]) < 0 && !args[2].equalsIgnoreCase(PrisonReglages.MINE_PVP))
                        || c == null || c[0] == null || c[1] == null) {
                    p.sendMessage("Choisis coin1 et coin2, puis /" + label + " mine creer <lettre A-Z ou PVP>. Ta position = le point d'arrivée.");
                    return;
                }
                String lettre = args[2].toUpperCase(Locale.ROOT);
                mines.creer(lettre, c[0], c[1], p.getLocation());
                p.sendMessage("Mine " + lettre + " créée et remplie. Point d'arrivée : ta position.");
            }
            case "arrivee" -> {
                Mine m = args.length > 2 ? mines.mines.get(args[2].toUpperCase(Locale.ROOT)) : null;
                if (m == null) {
                    p.sendMessage("/" + label + " mine arrivee <lettre> (à l'endroit où tu es)");
                    return;
                }
                m.arrivee = p.getLocation();
                mines.sauver();
                p.sendMessage("Point d'arrivée de la mine " + m.lettre + " déplacé ici.");
            }
            case "supprimer" -> {
                Mine m = args.length > 2 ? mines.mines.remove(args[2].toUpperCase(Locale.ROOT)) : null;
                mines.sauver();
                p.sendMessage(m == null ? "Pas de mine à cette lettre." : "Mine " + m.lettre + " supprimée (les blocs restent).");
            }
            default -> p.sendMessage("/" + label + " mine coin1 | coin2 | creer <lettre> | arrivee <lettre> | supprimer <lettre> | liste");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        List<String> choix = List.of();
        if (command.getName().equals("vendre") && args.length == 1) {
            choix = List.of("tout", "main");
        } else if (command.getName().equals("prisonadmin") && sender.hasPermission(PrisonMines.ADMIN)) {
            if (args.length == 1) {
                choix = List.of("argent", "rang", "pioche", "cle", "lootbox", "pet", "caisse", "caisses-test", "afk", "afk-test",
                        "corindon", "didacticiel", "voteparty", "reset", "remplir", "mine", "spawn", "mines-test", "recharger");
            } else if (args.length == 3 && args[0].equalsIgnoreCase("pet")) {
                choix = new ArrayList<>(reglages.raretesPet.keySet());
            } else if (args.length == 3 && args[0].equalsIgnoreCase("cle")) {
                choix = caisses.idsCaisses();
            } else if (args.length == 3 && args[0].equalsIgnoreCase("lootbox")) {
                choix = caisses.idsLootbox();
            } else if (args.length == 2 && args[0].equalsIgnoreCase("caisse")) {
                choix = List.of("poser", "retirer");
            } else if (args.length == 3 && args[0].equalsIgnoreCase("caisse")) {
                choix = caisses.idsCaisses();
            } else if (args.length == 3 && args[0].equalsIgnoreCase("pioche")) {
                choix = new ArrayList<>(reglages.ameliorations.keySet());
            } else if (args.length == 2 && args[0].equalsIgnoreCase("mine")) {
                choix = List.of("coin1", "coin2", "creer", "arrivee", "supprimer", "liste");
            } else if (args.length == 2 && (args[0].equalsIgnoreCase("argent") || args[0].equalsIgnoreCase("rang")
                    || args[0].equalsIgnoreCase("pioche") || args[0].equalsIgnoreCase("reset") || args[0].equalsIgnoreCase("cle") || args[0].equalsIgnoreCase("lootbox") || args[0].equalsIgnoreCase("pet")
                    || args[0].equalsIgnoreCase("didacticiel"))) {
                choix = Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            } else if (args.length == 3 && args[0].equalsIgnoreCase("argent")) {
                choix = List.of("voir", "donner", "retirer", "mettre");
            } else if (args.length == 5 && args[0].equalsIgnoreCase("argent")) {
                choix = List.of("dollars", "tokens", "essence");
            }
        } else if (command.getName().equals("cellule") && args.length == 1) {
            List<String> c = new ArrayList<>(List.of("ajouter", "retirer", "info"));
            c.addAll(cellules.nomsProprios());
            choix = c;
        } else if (command.getName().equals("mines") && args.length == 1) {
            choix = reglages.rangs.stream().map(r -> r.lettre().toLowerCase(Locale.ROOT)).toList();
        }
        for (String c : choix) {
            if (c.toLowerCase(Locale.ROOT).startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))) {
                out.add(c);
            }
        }
        return out;
    }

    /** Pour les autres modules plus tard (le PNJ du hub, le menu des modes) : la Prison est-elle ouverte a ce joueur ? */
    public boolean ouvertePour(Player p) {
        return peutEntrer(p);
    }
}
