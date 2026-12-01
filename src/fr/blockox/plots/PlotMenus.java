package fr.blockox.plots;

import fr.blockox.plots.PlotStore.Plot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/** Tous les menus des parcelles. Un joueur n'a jamais besoin de taper une commande : tout se fait ici, a la souris. */
final class PlotMenus implements Listener {
    private final PlotsModule plots;

    PlotMenus(PlotsModule plots) {
        this.plots = plots;
    }

    // ---------- les cases ----------
    /** Le titre d'un menu : en or, sur le fond sombre du pack Blockoxia (sans le pack, il reste lisible sur le gris). */
    private static Component title(String text) {
        return Txt.b(text, 0xE89A12);
    }

    private static ItemStack head(UUID uuid, Component name, Component... lore) {
        ItemStack item = Menu.icon(Material.PLAYER_HEAD, name, lore);
        if (uuid != null && item.getItemMeta() instanceof SkullMeta skull) {
            skull.setOwningPlayer(Bukkit.getOfflinePlayer(uuid));
            item.setItemMeta(skull);
        }
        return item;
    }

    private static Component click(String text) {
        return Txt.c("▶ " + text, Txt.GOLD);
    }

    private static Component space() {
        return Txt.c("", Txt.MUTED);
    }

    private Component[] infoLines(Plot plot) {
        World world = plots.plotWorld();
        int creatures = world == null ? 0 : plots.creatures(world, plot.id);
        return new Component[] {
            Txt.kv("Propriétaire", plot.ownerName, Txt.TEXT),
            Txt.kv("Créée le", Txt.date(plot.created), Txt.TEXT),
            Txt.kv("Amis", String.valueOf(plot.helpers.size()), Txt.TEXT),
            Txt.kv("Créatures", creatures + " / " + PlotsModule.CREATURE_CAP, creatures >= PlotsModule.CREATURE_CAP ? Txt.RED : Txt.TEXT),
            Txt.kv("Heure", PlotStore.TIME_NAMES[plot.time], Txt.TEXT),
            Txt.kv("Météo", plot.rain ? "Pluie" : "Beau temps", Txt.TEXT),
            Txt.kv("Visiteurs", plot.closed ? "Fermé" : "Bienvenue", plot.closed ? Txt.RED : Txt.GREEN)
        };
    }

    // ---------- le menu principal ----------
    void openMain(Player p) {
        Menu m = new Menu(5, title("Tes parcelles"));
        Plot cur = plots.current(p);
        Plot here = plots.plotAt(p.getLocation());
        PlotId hereId = plots.isPlotWorld(p.getWorld()) ? Grid.idAt(p.getLocation()) : null;
        List<Plot> mine = plots.store.ownedBy(p.getUniqueId());
        int max = plots.limit(p);

        if (cur != null) {
            m.set(4, head(p.getUniqueId(), Txt.b("Parcelle " + cur.id, Txt.GOLD), infoLines(cur)), null);
        } else {
            m.set(4, head(p.getUniqueId(), Txt.b("Pas encore de parcelle", Txt.GOLD),
                    Txt.c("Prends-en une : elle est à toi, protégée,", Txt.MUTED), Txt.c("et personne d'autre n'y construit.", Txt.MUTED)), null);
        }

        m.set(20, Menu.icon(Material.OAK_DOOR, Txt.b("Aller sur ma parcelle", Txt.TEXT),
                mine.isEmpty() ? Txt.c("Tu n'en as pas encore.", Txt.MUTED) : click(mine.size() > 1 ? "Choisir laquelle" : "Y aller")), q -> {
            List<Plot> list = plots.store.ownedBy(q.getUniqueId());
            if (list.isEmpty()) {
                Txt.bad(q, "Tu n'as pas encore de parcelle : prends-en une.");
            } else if (list.size() == 1) {
                q.closeInventory();
                plots.teleport(q, list.get(0));
            } else {
                openMine(q);
            }
        });

        boolean freeHere = hereId != null && here == null && !plots.busy.contains(hereId);
        m.set(21, Menu.icon(Material.GRASS_BLOCK, Txt.b("Nouvelle parcelle", Txt.GREEN),
                Txt.kv("Tes parcelles", mine.size() + " / " + max, mine.size() >= max ? Txt.RED : Txt.TEXT), space(),
                mine.size() >= max ? Txt.c("Les grades en donnent plus.", Txt.MUTED)
                        : click(freeHere ? "Prendre celle où tu es (" + hereId + ")" : "On t'en trouve une")), q -> {
            q.closeInventory();
            plots.claim(q, freeHere ? hereId : null);
        });

        m.set(22, Menu.icon(Material.ENDER_EYE, Txt.b("Visiter", Txt.AQUA),
                Txt.c("Les parcelles des autres joueurs.", Txt.MUTED), click("Voir la liste")), q -> openVisit(q, 0));

        m.set(23, Menu.icon(Material.CAKE, Txt.b("Mes amis", Txt.TEXT),
                Txt.c("Ils peuvent construire avec toi.", Txt.MUTED), cur == null ? Txt.c("Prends d'abord une parcelle.", Txt.MUTED) : click("Gérer")), q -> {
            Plot plot = plots.current(q);
            if (plot == null) {
                Txt.bad(q, "Prends d'abord une parcelle.");
            } else {
                openFriends(q, plot);
            }
        });

        m.set(24, Menu.icon(Material.CLOCK, Txt.b("Réglages", Txt.TEXT),
                Txt.c("L'heure, la météo, les visiteurs.", Txt.MUTED), cur == null ? Txt.c("Prends d'abord une parcelle.", Txt.MUTED) : click("Régler")), q -> {
            Plot plot = plots.current(q);
            if (plot == null) {
                Txt.bad(q, "Prends d'abord une parcelle.");
            } else {
                openSettings(q, plot);
            }
        });

        m.set(38, Menu.icon(Material.TNT, Txt.b("Tout effacer", Txt.RED),
                Txt.c("Remet ta parcelle à neuf : herbe et rien d'autre.", Txt.MUTED), Txt.c("Tes constructions sont perdues.", Txt.RED)), q -> {
            Plot plot = plots.current(q);
            if (plot == null || !plots.canManage(q, plot)) {
                Txt.bad(q, "Tu n'as pas de parcelle à effacer.");
                return;
            }
            openConfirm(q, "Tout effacer ?", "Ta parcelle " + plot.id + " redevient de l'herbe.", r -> {
                r.closeInventory();
                plots.wipe(r, plot);
            });
        });

        m.set(40, Menu.icon(Material.COMPASS, Txt.b("Retour au hub", Txt.GOLD), click("Y aller")), q -> {
            q.closeInventory();
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mvtp " + q.getName() + " hub");
        });

        m.set(42, Menu.icon(Material.BARRIER, Txt.b("Rendre la parcelle", Txt.RED),
                Txt.c("Elle est effacée et redevient libre.", Txt.MUTED)), q -> {
            Plot plot = plots.current(q);
            if (plot == null || !plots.canManage(q, plot)) {
                Txt.bad(q, "Tu n'as pas de parcelle à rendre.");
                return;
            }
            openConfirm(q, "Rendre la parcelle ?", "La parcelle " + plot.id + " est effacée pour toujours.", r -> {
                r.closeInventory();
                plots.abandon(r, plot);
            });
        });
        m.frame();
        p.openInventory(m.inv);
    }

    // ---------- mes parcelles (quand il en a plusieurs) ----------
    void openMine(Player p) {
        Menu m = new Menu(3, title("Mes parcelles"));
        int slot = 10;
        for (Plot plot : plots.store.ownedBy(p.getUniqueId())) {
            if (slot > 16) {
                break;
            }
            m.set(slot++, Menu.icon(Material.GRASS_BLOCK, Txt.b("Parcelle " + plot.id, Txt.GOLD), Txt.kv("Créée le", Txt.date(plot.created), Txt.TEXT),
                    click("Y aller")), q -> {
                q.closeInventory();
                plots.teleport(q, plot);
            });
        }
        m.set(22, Menu.icon(Material.ARROW, Txt.b("Retour", Txt.TEXT)), this::openMain);
        m.frame();
        p.openInventory(m.inv);
    }

    // ---------- visiter ----------
    void openVisit(Player p, int page) {
        List<Plot> list = new ArrayList<>(plots.store.all());
        // les joueurs en ligne d'abord, puis par nom
        list.sort(Comparator.comparing((Plot pl) -> Bukkit.getPlayer(pl.owner) == null).thenComparing(pl -> pl.ownerName.toLowerCase()));
        int pages = Math.max(1, (list.size() + 44) / 45);
        int pg = Math.max(0, Math.min(page, pages - 1));
        Menu m = new Menu(6, title("Visiter · page " + (pg + 1) + "/" + pages));
        for (int i = 0; i < 45 && pg * 45 + i < list.size(); i++) {
            Plot plot = list.get(pg * 45 + i);
            boolean online = Bukkit.getPlayer(plot.owner) != null;
            m.set(i, head(plot.owner, Txt.b("Parcelle de " + plot.ownerName, online ? Txt.GREEN : Txt.TEXT),
                    Txt.kv("Numéro", plot.id.toString(), Txt.TEXT), Txt.kv("Créée le", Txt.date(plot.created), Txt.TEXT),
                    Txt.c(online ? "● En ligne" : "○ Hors ligne", online ? Txt.GREEN : Txt.MUTED), space(),
                    plot.closed ? Txt.c("Fermée aux visiteurs", Txt.RED) : click("Y aller")), q -> {
                if (!plots.canEnter(q, plot)) {
                    Txt.bad(q, "La parcelle de " + plot.ownerName + " est fermée aux visiteurs.");
                    return;
                }
                q.closeInventory();
                plots.teleport(q, plot);
                Txt.say(q, "Bienvenue chez " + plot.ownerName + " !");
            });
        }
        if (list.isEmpty()) {
            m.set(22, Menu.icon(Material.PAPER, Txt.b("Personne pour l'instant", Txt.TEXT), Txt.c("Sois le premier à prendre une parcelle !", Txt.MUTED)), null);
        }
        if (pg > 0) {
            m.set(45, Menu.icon(Material.ARROW, Txt.b("Page précédente", Txt.TEXT)), q -> openVisit(q, pg - 1));
        }
        m.set(49, Menu.icon(Material.OAK_DOOR, Txt.b("Retour", Txt.TEXT)), this::openMain);
        if (pg < pages - 1) {
            m.set(53, Menu.icon(Material.ARROW, Txt.b("Page suivante", Txt.TEXT)), q -> openVisit(q, pg + 1));
        }
        m.frame();
        p.openInventory(m.inv);
    }

    // ---------- les amis ----------
    void openFriends(Player p, Plot plot) {
        Menu m = new Menu(4, title("Amis · parcelle " + plot.id));
        int slot = 0;
        for (Map.Entry<UUID, String> helper : plot.helpers.entrySet()) {
            if (slot >= 27) {
                break;
            }
            UUID id = helper.getKey();
            m.set(slot++, head(id, Txt.b(helper.getValue(), Txt.TEXT), Txt.c("Peut construire ici.", Txt.MUTED), Txt.c("▶ Clic : le retirer", Txt.RED)), q -> {
                plots.removeHelper(q, plot, id);
                openFriends(q, plot);
            });
        }
        if (plot.helpers.isEmpty()) {
            m.set(13, Menu.icon(Material.PAPER, Txt.b("Pas encore d'amis", Txt.TEXT), Txt.c("Ajoute un joueur : il construira avec toi.", Txt.MUTED)), null);
        }
        m.set(27, Menu.icon(Material.ARROW, Txt.b("Retour", Txt.TEXT)), this::openMain);
        m.set(31, Menu.icon(Material.EMERALD, Txt.b("Ajouter un ami", Txt.GREEN), Txt.c("Parmi les joueurs en ligne.", Txt.MUTED), click("Choisir")),
                q -> openAddFriend(q, plot));
        m.frame();
        p.openInventory(m.inv);
    }

    void openAddFriend(Player p, Plot plot) {
        Menu m = new Menu(4, title("Ajouter un ami"));
        int slot = 0;
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (slot >= 27 || other.getUniqueId().equals(plot.owner) || plot.helpers.containsKey(other.getUniqueId())) {
                continue;
            }
            m.set(slot++, head(other.getUniqueId(), Txt.b(other.getName(), Txt.TEXT), click("L'ajouter")), q -> {
                OfflinePlayer who = Bukkit.getOfflinePlayer(other.getUniqueId());
                plots.addHelper(q, plot, who);
                openFriends(q, plot);
            });
        }
        if (slot == 0) {
            m.set(13, Menu.icon(Material.PAPER, Txt.b("Personne d'autre en ligne", Txt.TEXT), Txt.c("Ou tape /plot add Pseudo.", Txt.MUTED)), null);
        }
        m.set(27, Menu.icon(Material.ARROW, Txt.b("Retour", Txt.TEXT)), q -> openFriends(q, plot));
        m.frame();
        p.openInventory(m.inv);
    }

    // ---------- les reglages ----------
    void openSettings(Player p, Plot plot) {
        Menu m = new Menu(3, title("Réglages · parcelle " + plot.id));
        m.set(11, Menu.icon(Material.CLOCK, Txt.b("Heure : " + PlotStore.TIME_NAMES[plot.time], Txt.GOLD),
                Txt.c("Tout le monde la voit sur ta parcelle.", Txt.MUTED), click("Changer")), q -> {
            plot.time = (plot.time + 1) % PlotStore.TIME_TICKS.length;
            plots.settingsChanged(plot);
            openSettings(q, plot);
        });
        m.set(13, Menu.icon(plot.rain ? Material.WATER_BUCKET : Material.SUNFLOWER, Txt.b("Météo : " + (plot.rain ? "Pluie" : "Beau temps"), Txt.AQUA),
                Txt.c("Tout le monde la voit sur ta parcelle.", Txt.MUTED), click("Changer")), q -> {
            plot.rain = !plot.rain;
            plots.settingsChanged(plot);
            openSettings(q, plot);
        });
        m.set(15, Menu.icon(plot.closed ? Material.IRON_DOOR : Material.OAK_DOOR,
                Txt.b("Visiteurs : " + (plot.closed ? "fermé" : "bienvenue"), plot.closed ? Txt.RED : Txt.GREEN),
                Txt.c(plot.closed ? "Seuls toi et tes amis peuvent entrer." : "Tout le monde peut venir regarder.", Txt.MUTED), click("Changer")), q -> {
            plot.closed = !plot.closed;
            plots.settingsChanged(plot);
            openSettings(q, plot);
        });
        m.set(22, Menu.icon(Material.ARROW, Txt.b("Retour", Txt.TEXT)), this::openMain);
        m.frame();
        p.openInventory(m.inv);
    }

    // ---------- la confirmation ----------
    void openConfirm(Player p, String question, String detail, Consumer<Player> yes) {
        Menu m = new Menu(3, title(question));
        m.set(11, Menu.icon(Material.LIME_CONCRETE, Txt.b("Oui", Txt.GREEN), Txt.c(detail, Txt.MUTED)), yes);
        m.set(13, Menu.icon(Material.PAPER, Txt.b(question, Txt.TEXT), Txt.c(detail, Txt.MUTED)), null);
        m.set(15, Menu.icon(Material.RED_CONCRETE, Txt.b("Non", Txt.RED), Txt.c("Retour au menu", Txt.MUTED)), this::openMain);
        m.frame();
        p.openInventory(m.inv);
    }

    // ---------- les clics ----------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu menu)) {
            return;
        }
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory() || !(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        Consumer<Player> action = menu.actions.get(e.getRawSlot());
        if (action != null) {
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
            // un menu ne s'ouvre pas pendant le clic d'un autre : au tick suivant
            Bukkit.getScheduler().runTask(plots.plugin, () -> action.accept(p));
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }
}
