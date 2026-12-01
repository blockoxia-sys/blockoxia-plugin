package fr.blockox.plots;

import fr.blockox.plots.PlotStore.Plot;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** /plot : sans rien, ouvre le menu. Les mots en francais et en anglais marchent tous les deux. */
final class PlotCommand implements TabExecutor {
    private static final List<String> SUBS = List.of("aide", "auto", "prendre", "maison", "visiter", "ajouter", "retirer", "info", "effacer", "rendre");
    private final PlotsModule plots;
    private final PlotMenus menus;

    PlotCommand(PlotsModule plots, PlotMenus menus) {
        this.plots = plots;
        this.menus = menus;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Commande reservee aux joueurs.");
            return true;
        }
        if (!plots.isPlotWorld(p.getWorld())) {
            Txt.bad(p, "Les parcelles, c'est dans le Créatif : passe par le portail du hub.");
            return true;
        }
        String sub = args.length == 0 ? "menu" : args[0].toLowerCase();
        String arg = args.length > 1 ? args[1] : null;
        switch (sub) {
            case "menu" -> menus.openMain(p);
            case "auto" -> plots.claim(p, null);
            case "prendre", "claim" -> {
                PlotId id = Grid.idAt(p.getLocation());
                if (id == null) {
                    Txt.bad(p, "Mets-toi sur une parcelle libre (pas sur le chemin).");
                } else {
                    plots.claim(p, id);
                }
            }
            case "maison", "home", "h" -> home(p, arg);
            case "visiter", "visit", "v" -> visit(p, arg);
            case "ajouter", "add", "trust" -> addHelper(p, arg);
            case "retirer", "remove", "untrust" -> removeHelper(p, arg);
            case "info", "i" -> info(p);
            case "effacer", "clear" -> {
                Plot plot = plots.current(p);
                if (plot == null || !plots.canManage(p, plot)) {
                    Txt.bad(p, "Tu n'as pas de parcelle à effacer.");
                } else {
                    menus.openConfirm(p, "Tout effacer ?", "Ta parcelle " + plot.id + " redevient de l'herbe.", q -> {
                        q.closeInventory();
                        plots.wipe(q, plot);
                    });
                }
            }
            case "rendre", "abandonner", "dispose" -> {
                Plot plot = plots.current(p);
                if (plot == null || !plots.canManage(p, plot)) {
                    Txt.bad(p, "Tu n'as pas de parcelle à rendre.");
                } else {
                    menus.openConfirm(p, "Rendre la parcelle ?", "La parcelle " + plot.id + " est effacée pour toujours.", q -> {
                        q.closeInventory();
                        plots.abandon(q, plot);
                    });
                }
            }
            default -> help(p);
        }
        return true;
    }

    private void help(Player p) {
        Txt.say(p, "Le plus simple : clic droit sur l'étoile de ta barre. Sinon :");
        String[][] lines = {
            {"/plot", "ouvrir le menu"}, {"/plot auto", "prendre une parcelle"}, {"/plot prendre", "prendre celle où tu es"},
            {"/plot maison [n]", "aller sur ta parcelle"}, {"/plot visiter Pseudo", "aller chez un joueur"},
            {"/plot ajouter Pseudo", "il construit avec toi"}, {"/plot retirer Pseudo", "il ne construit plus"}, {"/plot info", "la parcelle où tu es"}
        };
        for (String[] l : lines) {
            p.sendMessage(Txt.c("  " + l[0], Txt.GOLD).append(Txt.c("  " + l[1], Txt.MUTED)));
        }
    }

    private void home(Player p, String arg) {
        List<Plot> mine = plots.store.ownedBy(p.getUniqueId());
        if (mine.isEmpty()) {
            Txt.bad(p, "Tu n'as pas encore de parcelle : /plot auto");
            return;
        }
        int n = 1;
        try {
            n = arg == null ? 1 : Integer.parseInt(arg);
        } catch (NumberFormatException ignored) {
            // un mot au lieu d'un nombre : la premiere
        }
        plots.teleport(p, mine.get(Math.max(0, Math.min(n, mine.size()) - 1)));
    }

    private void visit(Player p, String name) {
        if (name == null) {
            menus.openVisit(p, 0);
            return;
        }
        List<Plot> list = plots.store.ownedBy(name);
        if (list.isEmpty()) {
            Txt.bad(p, name + " n'a pas de parcelle.");
            return;
        }
        Plot plot = list.get(0);
        if (!plots.canEnter(p, plot)) {
            Txt.bad(p, "La parcelle de " + plot.ownerName + " est fermée aux visiteurs.");
            return;
        }
        plots.teleport(p, plot);
        Txt.say(p, "Bienvenue chez " + plot.ownerName + " !");
    }

    private void addHelper(Player p, String name) {
        Plot plot = plots.current(p);
        if (plot == null || !plots.canManage(p, plot)) {
            Txt.bad(p, "Tu n'as pas de parcelle.");
            return;
        }
        if (name == null) {
            menus.openAddFriend(p, plot);
            return;
        }
        OfflinePlayer who = Bukkit.getPlayerExact(name);
        if (who == null) {
            who = Bukkit.getOfflinePlayerIfCached(name);
        }
        if (who == null) {
            Txt.bad(p, name + " n'est jamais venu sur le serveur.");
            return;
        }
        plots.addHelper(p, plot, who);
    }

    private void removeHelper(Player p, String name) {
        Plot plot = plots.current(p);
        if (plot == null || !plots.canManage(p, plot)) {
            Txt.bad(p, "Tu n'as pas de parcelle.");
            return;
        }
        if (name == null) {
            menus.openFriends(p, plot);
            return;
        }
        for (Map.Entry<UUID, String> helper : plot.helpers.entrySet()) {
            if (helper.getValue().equalsIgnoreCase(name)) {
                plots.removeHelper(p, plot, helper.getKey());
                return;
            }
        }
        Txt.bad(p, name + " n'est pas dans tes amis.");
    }

    private void info(Player p) {
        PlotId id = Grid.idAt(p.getLocation());
        if (id == null) {
            Txt.say(p, "Tu es sur un chemin.");
            return;
        }
        Plot plot = plots.store.get(id);
        if (plot == null) {
            Txt.say(p, "La parcelle " + id + " est libre : /plot prendre");
            return;
        }
        Txt.say(p, "Parcelle " + id + " de " + plot.ownerName + ", créée le " + Txt.date(plot.created)
                + (plot.helpers.isEmpty() ? "." : ", amis : " + String.join(", ", plot.helpers.values()) + "."));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) {
                if (s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase();
            List<String> names = new ArrayList<>();
            if (sub.equals("visiter") || sub.equals("visit")) {
                names.addAll(plots.store.ownerNames());
            } else if (sub.equals("ajouter") || sub.equals("add")) {
                Bukkit.getOnlinePlayers().forEach(pl -> names.add(pl.getName()));
            } else if ((sub.equals("retirer") || sub.equals("remove")) && sender instanceof Player p) {
                Plot plot = plots.current(p);
                if (plot != null) {
                    names.addAll(plot.helpers.values());
                }
            }
            for (String n : names) {
                if (n.toLowerCase().startsWith(args[1].toLowerCase())) {
                    out.add(n);
                }
            }
        }
        return out;
    }
}
