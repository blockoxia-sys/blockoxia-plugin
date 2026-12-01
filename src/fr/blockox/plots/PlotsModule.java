package fr.blockox.plots;

import fr.blockox.Site;
import fr.blockox.plots.PlotStore.Plot;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.WeatherType;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

/** Les parcelles du Creatif : qui a quoi, et tout ce qu'on peut faire sur une parcelle. Les menus, la commande et les
 * protections passent tous par ici. */
public final class PlotsModule {
    /** Creatures et objets (animaux, chariots, supports d'armure...) au plus sur une parcelle : au-dela, le serveur rame. */
    static final int CREATURE_CAP = 50;

    final JavaPlugin plugin;
    final PlotStore store;
    /** Les parcelles qu'on est en train de vider : on n'y construit pas, on ne les donne pas. */
    final Set<PlotId> busy = new HashSet<>();
    private final NamespacedKey menuItemKey;

    public PlotsModule(JavaPlugin plugin) {
        this.plugin = plugin;
        this.store = new PlotStore(plugin.getDataFolder(), plugin.getLogger());
        this.menuItemKey = new NamespacedKey(plugin, "plot_menu");
    }

    public void enable() {
        store.load();
        PlotMenus menus = new PlotMenus(this);
        PlotCommand command = new PlotCommand(this, menus);
        PluginCommand cmd = plugin.getCommand("plot");
        if (cmd != null) {
            cmd.setExecutor(command);
            cmd.setTabCompleter(command);
        }
        PluginManager pm = Bukkit.getPluginManager();
        pm.registerEvents(menus, plugin);
        pm.registerEvents(new PlotProtection(this), plugin);
        pm.registerEvents(new PlotVisits(this, menus), plugin);
        pm.registerEvents(new PlotReturn(this), plugin);
    }

    public void disable() {
        store.save();
    }

    // ---------- ou suis-je, qu'ai-je le droit de faire ----------
    boolean isPlotWorld(World world) {
        return world != null && world.getGenerator() instanceof PlotGenerator;
    }

    World plotWorld() {
        for (World world : Bukkit.getWorlds()) {
            if (isPlotWorld(world)) {
                return world;
            }
        }
        return null;
    }

    boolean isAdmin(Player p) {
        return p.hasPermission("blockoxia.plots.admin");
    }

    /** Le nombre de parcelles permis : 1, ou celui du grade (blockoxia.plots.N), plus 1 pour le Premium. */
    int limit(Player p) {
        if (isAdmin(p)) {
            return 99;
        }
        int base = 1;
        for (int n = 5; n >= 2; n--) {
            if (p.hasPermission("blockoxia.plots." + n)) {
                base = n;
                break;
            }
        }
        return p.hasPermission("blockoxia.plots.bonus") ? base + 1 : base;
    }

    Plot plotAt(Location loc) {
        return isPlotWorld(loc.getWorld()) ? store.get(Grid.idAt(loc)) : null;
    }

    /** Ce que personne ne touche, meme le staff : les chemins (et leurs panneaux, leurs bordures), et la bedrock
     * (cassee, on tombe sous la carte). */
    boolean isProtectedForAll(Location loc) {
        return isPlotWorld(loc.getWorld())
                && (Grid.isRoad(loc.getBlockX(), loc.getBlockZ()) || loc.getBlockY() <= loc.getWorld().getMinHeight());
    }

    boolean canBuild(Player p, Location loc) {
        if (isProtectedForAll(loc)) {
            return false;
        }
        if (!isPlotWorld(loc.getWorld()) || isAdmin(p)) {
            return true;
        }
        Plot plot = plotAt(loc);
        return plot != null && plot.canBuild(p.getUniqueId()) && !busy.contains(plot.id);
    }

    boolean canEnter(Player p, Plot plot) {
        return plot == null || !plot.closed || plot.canBuild(p.getUniqueId()) || isAdmin(p);
    }

    boolean canManage(Player p, Plot plot) {
        return plot != null && (plot.owner.equals(p.getUniqueId()) || isAdmin(p));
    }

    /** La parcelle dont on parle : celle sous ses pieds si c'est la sienne, sinon sa premiere. */
    Plot current(Player p) {
        Plot here = plotAt(p.getLocation());
        if (here != null && canManage(p, here)) {
            return here;
        }
        List<Plot> mine = store.ownedBy(p.getUniqueId());
        return mine.isEmpty() ? null : mine.get(0);
    }

    // ---------- prendre, aller, rendre ----------
    /** Donne une parcelle : celle-ci (id), ou la premiere libre (id = null). */
    void claim(Player p, PlotId id) {
        World world = plotWorld();
        if (world == null) {
            Txt.bad(p, "Le monde des parcelles n'est pas chargé.");
            return;
        }
        int owned = store.ownedBy(p.getUniqueId()).size(), max = limit(p);
        if (owned >= max) {
            Txt.bad(p, "Tu as déjà " + Txt.plural(owned, "parcelle") + " sur " + max + ". Les grades en donnent plus : " + Site.NAME);
            return;
        }
        if (id == null) {
            id = store.nextFree(busy);
        } else if (store.get(id) != null || busy.contains(id)) {
            Txt.bad(p, "Cette parcelle est déjà prise.");
            return;
        }
        Plot plot = store.claim(id, p.getUniqueId(), p.getName());
        setWalls(world, id, PlotGenerator.WALL_TAKEN);
        placeSign(world, plot);
        teleport(p, plot);
        p.showTitle(Title.title(Txt.b("NOUVELLE PARCELLE", Txt.GOLD), Txt.c("Elle est à toi : construis !", Txt.TEXT)));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        Txt.good(p, "La parcelle " + id + " est à toi. Personne d'autre ne peut y construire.");
    }

    void teleport(Player p, Plot plot) {
        World world = plotWorld();
        if (world != null) {
            p.teleportAsync(Grid.entrance(world, plot.id));
        }
    }

    /** La bordure en dalles autour de la parcelle : en quartz quand elle est prise, en pierre quand elle est libre. */
    void setWalls(World world, PlotId id, Material material) {
        int x0 = Grid.minX(id), z0 = Grid.minZ(id), y = Grid.FLOOR + 1;
        for (int i = 0; i < Grid.PLOT; i++) {
            world.getBlockAt(x0 + i, y, z0 - 1).setType(material, false);
            world.getBlockAt(x0 + i, y, z0 + Grid.PLOT).setType(material, false);
            world.getBlockAt(x0 - 1, y, z0 + i).setType(material, false);
            world.getBlockAt(x0 + Grid.PLOT, y, z0 + i).setType(material, false);
        }
    }

    /** Le panneau, sur le chemin, a cote de l'entree. */
    private Block signBlock(World world, PlotId id) {
        return world.getBlockAt(Grid.minX(id) + Grid.PLOT / 2 - 3, Grid.FLOOR + 1, Grid.minZ(id) - 2);
    }

    void placeSign(World world, Plot plot) {
        Block block = signBlock(world, plot.id);
        block.setType(Material.OAK_SIGN, false);
        if (block.getBlockData() instanceof org.bukkit.block.data.type.Sign data) {
            data.setRotation(BlockFace.NORTH);
            block.setBlockData(data, false);
        }
        if (block.getState() instanceof Sign sign) {
            SignSide side = sign.getSide(Side.FRONT);
            side.line(0, Txt.b("PARCELLE", 0x8A5A00));
            side.line(1, Txt.c(plot.ownerName, 0x1E1E28));
            side.line(2, Txt.c(plot.id.toString(), 0x55555F));
            side.line(3, Txt.c("/plot visit", 0x55555F));
            sign.setWaxed(true);
            sign.update(true, false);
        }
    }

    private void removeSign(World world, PlotId id) {
        Block block = signBlock(world, id);
        if (block.getType() == Material.OAK_SIGN) {
            block.setType(Material.AIR, false);
        }
    }

    private BoundingBox box(World world, PlotId id) {
        return new BoundingBox(Grid.minX(id), world.getMinHeight(), Grid.minZ(id),
                Grid.minX(id) + Grid.PLOT, world.getMaxHeight(), Grid.minZ(id) + Grid.PLOT);
    }

    /** Remet la parcelle comme neuve, un morceau a chaque tick pour ne pas faire ramer le serveur. */
    void clear(Plot plot, Runnable after) {
        World world = plotWorld();
        if (world == null || busy.contains(plot.id)) {
            return;
        }
        busy.add(plot.id);
        for (Player p : world.getPlayers()) {
            if (plot.id.equals(Grid.idAt(p.getLocation()))) {
                p.teleportAsync(Grid.entrance(world, plot.id));
            }
        }
        for (Entity e : world.getNearbyEntities(box(world, plot.id))) {
            if (!(e instanceof Player)) {
                e.remove();
            }
        }
        new PlotCleaner(world, plot.id, () -> {
            busy.remove(plot.id);
            after.run();
        }).runTaskTimer(plugin, 1L, 1L);
    }

    void wipe(Player p, Plot plot) {
        Txt.say(p, "On remet la parcelle " + plot.id + " à neuf...");
        clear(plot, () -> {
            if (p.isOnline()) {
                Txt.good(p, "Ta parcelle est toute neuve.");
            }
        });
    }

    void abandon(Player p, Plot plot) {
        Txt.say(p, "On vide la parcelle " + plot.id + "...");
        clear(plot, () -> {
            store.remove(plot.id);
            World world = plotWorld();
            if (world != null) {
                setWalls(world, plot.id, PlotGenerator.WALL_FREE);
                removeSign(world, plot.id);
            }
            if (p.isOnline()) {
                Txt.good(p, "La parcelle " + plot.id + " est rendue.");
            }
        });
    }

    // ---------- amis ----------
    void addHelper(Player p, Plot plot, OfflinePlayer who) {
        if (who.getUniqueId().equals(plot.owner)) {
            Txt.bad(p, "C'est déjà ta parcelle.");
            return;
        }
        plot.helpers.put(who.getUniqueId(), who.getName() == null ? "?" : who.getName());
        store.save();
        Txt.good(p, who.getName() + " peut maintenant construire sur ta parcelle.");
        if (who.getPlayer() != null) {
            Txt.good(who.getPlayer(), p.getName() + " t'a ajouté à sa parcelle " + plot.id + " : tu peux y construire.");
        }
    }

    void removeHelper(Player p, Plot plot, java.util.UUID who) {
        String name = plot.helpers.remove(who);
        store.save();
        Txt.say(p, (name == null ? "Ce joueur" : name) + " ne peut plus construire sur ta parcelle.");
    }

    // ---------- reglages et vue ----------
    /** Ce que voit un joueur sur une parcelle : l'heure et la meteo choisies par le proprietaire. Ailleurs : le monde. */
    void applyView(Player p, Plot plot) {
        if (plot == null) {
            p.resetPlayerTime();
            p.resetPlayerWeather();
            return;
        }
        p.setPlayerTime(PlotStore.TIME_TICKS[plot.time], false);
        p.setPlayerWeather(plot.rain ? WeatherType.DOWNFALL : WeatherType.CLEAR);
    }

    List<Player> playersOn(Plot plot) {
        List<Player> list = new ArrayList<>();
        World world = plotWorld();
        if (world == null) {
            return list;
        }
        for (Player p : world.getPlayers()) {
            if (plot.id.equals(Grid.idAt(p.getLocation()))) {
                list.add(p);
            }
        }
        return list;
    }

    void settingsChanged(Plot plot) {
        store.save();
        for (Player p : playersOn(plot)) {
            if (!canEnter(p, plot)) {
                Txt.bad(p, "La parcelle de " + plot.ownerName + " est fermée aux visiteurs.");
                teleport(p, plot);
            } else {
                applyView(p, plot);
            }
        }
    }

    static boolean counts(Entity e) {
        return !(e instanceof Player) && !(e instanceof Item) && !(e instanceof ExperienceOrb) && !(e instanceof Projectile)
                && !(e instanceof FallingBlock);
    }

    int creatures(World world, PlotId id) {
        int n = 0;
        for (Entity e : world.getNearbyEntities(box(world, id))) {
            if (counts(e)) {
                n++;
            }
        }
        return n;
    }

    // ---------- l'etoile du menu, dans la barre ----------
    ItemStack menuItem() {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Txt.b("✦ Mes parcelles ✦", Txt.GOLD));
        meta.lore(List.of(Txt.c("Clic droit : ouvrir le menu", Txt.MUTED)));
        meta.getPersistentDataContainer().set(menuItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    boolean isMenuItem(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(menuItemKey, PersistentDataType.BYTE);
    }

    void giveMenuItem(Player p) {
        for (ItemStack item : p.getInventory().getContents()) {
            if (isMenuItem(item)) {
                return;
            }
        }
        if (p.getInventory().getItem(8) == null) {
            p.getInventory().setItem(8, menuItem());
        } else {
            p.getInventory().addItem(menuItem());
        }
    }
}
