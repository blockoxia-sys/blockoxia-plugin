package fr.blockox.staff;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** L'OUTIL DES DECORS (Meox, 01/12 : "on importe et on PLACE dans la map les elements, comme Paladium ; et qu'on puisse
 * ANIMER ; des effets de feuilles"). Les modeles 3D du pack (Blockoxia_Pack/modeles_deco/, faits dans Blockbench) se
 * posent dans la map SANS MOD : une entite item_display par morceau, des barrieres invisibles dedans.
 *   /deco <nom>      : le decor apparait 3 blocs devant toi, tourne vers toi
 *   /deco tourner    : le decor le plus proche tourne d'un quart de tour
 *   /deco retirer    : enleve le decor le plus proche (ses morceaux, ses barrieres, sa lumiere)
 * decors.yml decrit chaque decor : ses morceaux (le fixe et l'anime), l'animation (balance, tourne, flotte), les
 * particules (des feuilles qui tombent), les blocs de lumiere. L'animation est faite par le serveur toutes les
 * 10 ticks, et le jeu la lisse entre deux (interpolation des item_display) : aucun mod, presque rien a calculer. */
public final class DecoTool implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = "blockoxia.dev.deco";
    private static final int STEP = 10;                     // ticks entre deux poses de l'animation

    /** offset : le DECALAGE du morceau, en blocs (01/12 : un arbre de 6 blocs = 3 modeles de 2 blocs empiles). */
    /** rot : l'orientation du morceau (quaternion x, y, z, w, repere de l'entite) ou null ; axisVec et center : un axe
     * quelconque et le point par ou il passe (en blocs, repere de l'entite) pour la balance d'un morceau oriente. */
    private record Part(String model, String anim, String axis, double[] pivot, double amplitude, double period,
                        double[] offset, float[] rot, double[] axisVec, double[] center, String bone) {
    }

    /** scale : la taille (1 = celle de Blockbench) ; boxes : les boites de barrieres ; portal : le monde ou envoie le
     * portail (ou null), portalMessage : ce qu'il dit s'il n'envoie nulle part (la Prison, bientot), portalZone : ou il
     * faut entrer (unites de Blockbench). clip / walk : un decor anime par images cles (DecoAnimation : les gobelins),
     * chaque morceau suit son os (Part.bone). */
    private record Deco(String name, double centerHeight, List<double[]> boxes, List<Part> parts, Particle particle,
                        Color color, double[] zone, double perSecond, List<double[]> lights, double scale, String portal,
                        String portalMessage, double[] portalZone, boolean glowing, String clip,
                        DecoAnimation.Walk walk) {
    }

    private final JavaPlugin plugin;
    private final NamespacedKey nameKey, partKey, groupKey, blocksKey;
    private final Map<String, Deco> decos = new LinkedHashMap<>();
    private final Random random = new Random();

    public DecoTool(JavaPlugin plugin) {
        this.plugin = plugin;
        this.nameKey = new NamespacedKey(plugin, "deco");
        this.partKey = new NamespacedKey(plugin, "deco_morceau");
        this.groupKey = new NamespacedKey(plugin, "deco_groupe");
        this.blocksKey = new NamespacedKey(plugin, "deco_barrieres");
    }

    private DecoAnimation anim;

    public void enable() {
        anim = new DecoAnimation(plugin);
        load();
        if (plugin.getCommand("deco") != null) {
            plugin.getCommand("deco").setExecutor(this);
            plugin.getCommand("deco").setTabCompleter(this);
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, STEP);
        Bukkit.getPluginManager().registerEvents(new BuilderWand(), plugin);
        Bukkit.getPluginManager().registerEvents(new Portals(), plugin);
        Bukkit.getPluginManager().registerEvents(new Recalibrate(), plugin);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (World w : Bukkit.getWorlds()) {
                w.getEntitiesByClass(ItemDisplay.class).forEach(this::recalibrate);
            }
        }, 60L);
    }

    // ---------- les decors poses avant le 01/12 : barrieres recalculees une fois ----------

    /** Version du calcul des barrieres : 2 = avec le demi-tour du jeu (voir toWorld). */
    private static final int BLOCKS_VERSION = 2;
    private final NamespacedKey versionKey = new NamespacedKey("blockoxia", "deco_version");

    /** Avant le 01/12, les barrieres etaient calculees en miroir (sans le demi-tour du jeu) : sur un decor non
     * symetrique (le marche, le panneau), le mur invisible tombait du mauvais cote. On les recalcule une fois. */
    private final NamespacedKey lightKey = new NamespacedKey("blockoxia", "deco_lumiere");

    /** La lumiere d'un decor : celle du bloc d'air ou on l'a pose (un decor qui a une lampe : au moins 12). */
    private static org.bukkit.entity.Display.Brightness lightOf(Block feet, Deco deco) {
        int block = feet.getLightFromBlocks();
        if (!deco.lights().isEmpty()) {
            block = Math.max(block, 12);
        }
        return new org.bukkit.entity.Display.Brightness(block, feet.getLightFromSky());
    }

    private void recalibrate(ItemDisplay d) {
        PersistentDataContainer pdc = d.getPersistentDataContainer();
        // les decors poses avant le 01/12 au soir prenaient la lumiere de l'interieur d'un bloc : noirs. Une fois.
        Deco lit = decos.get(pdc.get(nameKey, PersistentDataType.STRING));
        if (lit != null && !pdc.has(lightKey, PersistentDataType.INTEGER)) {
            if (!lit.glowing()) {
                Location l = d.getLocation();
                d.setBrightness(lightOf(d.getWorld().getBlockAt(l.getBlockX(),
                        (int) Math.floor(l.getY() - lit.centerHeight() + 1e-6), l.getBlockZ()), lit));
            }
            pdc.set(lightKey, PersistentDataType.INTEGER, 1);
        }
        Integer part = pdc.get(partKey, PersistentDataType.INTEGER);
        if (part != null && part == 0) {
            Bukkit.getScheduler().runTask(plugin, () -> completeParts(d));   // au tick suivant : pas pendant le chargement
        }
        Integer version = pdc.get(versionKey, PersistentDataType.INTEGER);
        if (part == null || part != 0 || (version != null && version >= BLOCKS_VERSION)) {
            return;
        }
        Deco deco = decos.get(pdc.get(nameKey, PersistentDataType.STRING));
        if (deco != null) {
            clearBlocks(d);
            placeBlocks(d, deco);
        }
    }

    private final class Recalibrate implements org.bukkit.event.Listener {
        @org.bukkit.event.EventHandler
        public void onLoad(org.bukkit.event.world.EntitiesLoadEvent e) {
            for (Entity entity : e.getEntities()) {
                if (entity instanceof ItemDisplay d) {
                    recalibrate(d);
                }
            }
        }
    }

    // ---------- les reglages ----------

    private void load() {
        File file = new File(plugin.getDataFolder(), "decors.yml");
        try {
            if (!file.exists()) {
                Files.createDirectories(file.getParentFile().toPath());
                Files.writeString(file.toPath(), DEFAULTS, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("decors.yml non cree : " + e.getMessage());
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        // les decors ajoutes depuis (dans le code) arrivent dans le fichier sans toucher a ceux deja regles
        try {
            YamlConfiguration def = new YamlConfiguration();
            def.loadFromString(DEFAULTS);
            ConfigurationSection d = def.getConfigurationSection("decors");
            boolean changed = false;
            if (d != null) {
                for (String k : d.getKeys(false)) {
                    // "rev" : quand un decor du code change (un nouveau modele, des morceaux en plus), on monte son
                    // numero : l'ancien reglage du fichier est alors remplace une fois (sinon il gagnerait toujours)
                    if (!yml.contains("decors." + k) || yml.getInt("decors." + k + ".rev", 0) < d.getInt(k + ".rev", 0)) {
                        yml.set("decors." + k, d.get(k));
                        changed = true;
                    }
                }
            }
            if (changed) {
                yml.save(file);
            }
        } catch (InvalidConfigurationException | IOException e) {
            plugin.getLogger().warning("decors.yml : decors par defaut non ajoutes : " + e.getMessage());
        }
        ConfigurationSection s = yml.getConfigurationSection("decors");
        if (s != null) {
            readDecos(s);
        }
        // les decors ecrits par les outils (les chaines du hub...) : un fichier par chantier, regenere par son outil
        File[] extra = new File(plugin.getDataFolder(), "decors").listFiles((dir, n) -> n.endsWith(".yml"));
        if (extra != null) {
            java.util.Arrays.sort(extra);
            for (File f : extra) {
                ConfigurationSection x = YamlConfiguration.loadConfiguration(f).getConfigurationSection("decors");
                if (x != null) {
                    readDecos(x);
                }
            }
        }
        plugin.getLogger().info("Decors 3D : " + decos.size());
    }

    private void readDecos(ConfigurationSection s) {
        for (String name : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(name);
            if (c == null) {
                continue;
            }
            List<Part> parts = new ArrayList<>();
            if (c.isList("parties")) {
                for (Map<?, ?> m : c.getMapList("parties")) {
                    double[] r = nums(m.get("rot"), 4, null);
                    parts.add(new Part(String.valueOf(m.get("modele")), m.get("animation") == null ? null
                            : String.valueOf(m.get("animation")), m.get("axe") instanceof String a ? a : "y",
                            nums(m.get("pivot"), 3, new double[]{8, 8, 8}), num(m.get("amplitude"), 5), num(m.get("periode"), 3),
                            nums(m.get("decalage"), 3, new double[]{0, 0, 0}),
                            r == null ? null : new float[]{(float) r[0], (float) r[1], (float) r[2], (float) r[3]},
                            m.get("axe") instanceof List<?> ? nums(m.get("axe"), 3, null) : null, nums(m.get("centre"), 3, null),
                            m.get("os") == null ? null : String.valueOf(m.get("os"))));
                }
            } else {
                parts.add(new Part(name, c.getString("animation"), c.getString("axe", "y"),
                        nums(c.getList("pivot"), 3, new double[]{8, 8, 8}), c.getDouble("amplitude", 5), c.getDouble("periode", 3),
                        new double[]{0, 0, 0}, null, null, null, null));
            }
            // un decor anime par images cles (les gobelins) : son clip, ou sa marche (aller-retour devant lui)
            ConfigurationSection mv = c.getConfigurationSection("marche");
            DecoAnimation.Walk walk = mv == null ? null : new DecoAnimation.Walk(mv.getDouble("longueur", 6),
                    Math.max(0.2, mv.getDouble("vitesse", 0.85)), mv.getDouble("pause", 3), mv.getString("clip", "marche"),
                    mv.getString("repos", "repos_marche"));
            Particle particle = null;
            Color color = null;
            double[] zone = null;
            double perSecond = 0;
            ConfigurationSection p = c.getConfigurationSection("particules");
            if (p != null) {
                try {
                    particle = Particle.valueOf(p.getString("type", "CHERRY_LEAVES"));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("decors.yml : particule inconnue pour " + name);
                }
                double[] rgb = nums(p.getList("couleur"), 3, new double[]{96, 160, 70});
                color = Color.fromRGB((int) rgb[0], (int) rgb[1], (int) rgb[2]);
                zone = nums(p.getList("zone"), 6, new double[]{0, 0, 0, 16, 16, 16});
                perSecond = p.getDouble("par-seconde", 1);
            }
            List<double[]> lights = new ArrayList<>();
            for (Object o : c.getList("lumiere", List.of())) {
                lights.add(nums(o, 3, new double[]{8, 8, 8}));
            }
            List<double[]> boxes = new ArrayList<>();
            double[] one = nums(c.getList("boite"), 6, new double[0]);
            if (one.length == 6) {
                boxes.add(one);
            }
            for (Object o : c.getList("boites", List.of())) {
                double[] b = nums(o, 6, new double[0]);
                if (b.length == 6) {
                    boxes.add(b);
                }
            }
            ConfigurationSection portal = c.getConfigurationSection("portail");
            decos.put(name, new Deco(name, c.getDouble("hauteur-centre", 0.5), boxes, parts, particle, color, zone, perSecond,
                    lights, c.getDouble("echelle", 1.0), portal == null ? null : portal.getString("monde"),
                    portal == null ? null : portal.getString("message"),
                    nums(c.getList("zone-portail"), 6, new double[0]), c.getBoolean("lumineux", false),
                    c.getString("clip"), walk));
        }
    }

    private static double num(Object o, double def) {
        return o instanceof Number n ? n.doubleValue() : def;
    }

    private static double[] nums(Object o, int size, double[] def) {
        if (!(o instanceof List<?> l) || l.size() != size) {
            return def;
        }
        double[] out = new double[size];
        for (int i = 0; i < size; i++) {
            out[i] = num(l.get(i), 0);
        }
        return out;
    }

    // ---------- les commandes ----------

    private static Component msg(String s, NamedTextColor c) {
        return Component.text(s, c);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // /deco plan <nom> [retirer] : un PLAN de decors (plans/<nom>.yml), pose ou retire d'un coup ; marche aussi
        // depuis la console (les ponts du hub, 01/12)
        // /deco recharger : relit decors.yml et decors/*.yml sans redemarrer (regler les chaines du hub, 02/12) ; les
        // decors deja poses gardent leurs morceaux : reposer leur plan pour voir les changements
        if (args.length >= 1 && args[0].equalsIgnoreCase("recharger") && sender.hasPermission(PERMISSION)) {
            decos.clear();
            load();
            sender.sendMessage("Decors recharges : " + decos.size());
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("plan") && sender.hasPermission(PERMISSION)) {
            boolean remove = args.length >= 3 && args[2].equalsIgnoreCase("retirer");
            sender.sendMessage(remove ? removePlan(args[1]) : runPlan(args[1]));
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Seul un joueur peut poser un decor (sauf /deco plan).");
            return true;
        }
        if (!p.hasPermission(PERMISSION)) {
            p.sendMessage(msg("Réservé aux devs.", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0) {
            p.sendMessage(msg("/deco <nom> · /deco tourner · /deco retirer", NamedTextColor.GOLD));
            p.sendMessage(msg("Décors : " + String.join(", ", decos.keySet()), NamedTextColor.GRAY));
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "outil", "baguette" -> {
                p.getInventory().addItem(wand(null));
                p.sendMessage(msg("Voilà la baguette du builder !", NamedTextColor.GOLD));
                p.sendMessage(msg("Clic droit dans le vide : choisir un décor · Clic droit sur un bloc : le poser", NamedTextColor.GRAY));
                p.sendMessage(msg("Accroupi + clic droit / gauche : le tourner d'un pas (15°) · Clic gauche : le retirer",
                        NamedTextColor.GRAY));
            }
            case "pas" -> {
                int step;
                try {
                    step = args.length >= 2 ? Integer.parseInt(args[1]) : 15;
                } catch (NumberFormatException ex) {
                    step = 0;
                }
                if (step < 1 || step > 180) {
                    p.sendMessage(msg("Exemple : /deco pas 15  (ou 45, ou 90)", NamedTextColor.RED));
                    return true;
                }
                turnStep.put(p.getUniqueId(), step);
                p.sendMessage(msg("Accroupi + clic : le décor tourne de " + step + "° à chaque fois.", NamedTextColor.GREEN));
            }
            case "retirer" -> {
                List<ItemDisplay> group = nearestGroup(p);
                if (group.isEmpty()) {
                    p.sendMessage(msg("Aucun décor à moins de 8 blocs.", NamedTextColor.RED));
                    return true;
                }
                for (ItemDisplay d : group) {
                    clearBlocks(d);
                    d.remove();
                }
                p.sendMessage(msg("Décor retiré.", NamedTextColor.GREEN));
            }
            case "tourner" -> {
                List<ItemDisplay> group = nearestGroup(p);
                if (group.isEmpty()) {
                    p.sendMessage(msg("Aucun décor à moins de 8 blocs.", NamedTextColor.RED));
                    return true;
                }
                int angle = turn(group, args.length >= 2 ? parseOr(args[1], stepOf(p)) : stepOf(p));
                p.sendMessage(msg("Décor tourné : " + angle + "°.", NamedTextColor.GREEN));
            }
            default -> {
                Deco deco = decos.get(args[0].toLowerCase());
                if (deco == null) {
                    p.sendMessage(msg("Décor inconnu. Les décors : " + String.join(", ", decos.keySet()), NamedTextColor.RED));
                    return true;
                }
                place(p, deco);
            }
        }
        return true;
    }

    /** Le decor 3 blocs devant le joueur, sur le meme sol, tourne d'un quart de tour pres pour lui faire face. */
    private void place(Player p, Deco deco) {
        float yaw = Math.round(p.getLocation().getYaw() / 90f) * 90f;
        double rad = Math.toRadians(yaw);
        Block feet = p.getLocation().getBlock();
        int bx = feet.getX() + (int) Math.round(-Math.sin(rad) * 3);
        int bz = feet.getZ() + (int) Math.round(Math.cos(rad) * 3);
        placeAt(p, p.getWorld().getBlockAt(bx, feet.getY(), bz), yaw + 180, deco);   // le devant vers le joueur
    }

    /** Le decor pose sur le bloc "feet" (le bloc ou seraient ses pieds), tourne de yaw (le devant vers le joueur). */
    private void placeAt(Player p, Block feet, float yaw, Deco deco) {
        placeAt(p, feet, yaw, deco, null);
    }

    private void placeAt(Player p, Block feet, float yaw, Deco deco, String plan) {
        Location at = new Location(feet.getWorld(), feet.getX() + 0.5, feet.getY() + deco.centerHeight(), feet.getZ() + 0.5,
                yaw, 0);
        String group = UUID.randomUUID().toString();
        // un modele prend la lumiere du bloc ou se trouve son centre : dans une marche, un sol ou sous un pont, ce
        // bloc est plein, donc NOIR (Meox, 01/12). On lui donne la lumiere du bloc d'air ou on l'a pose (le ciel
        // s'assombrit toujours la nuit : c'est le jeu qui le calcule). Un decor "lumineux" eclaire a fond (neon).
        org.bukkit.entity.Display.Brightness light = deco.glowing()
                ? new org.bukkit.entity.Display.Brightness(15, 15) : lightOf(feet, deco);
        ItemDisplay first = null;
        for (int i = 0; i < deco.parts().size(); i++) {
            ItemDisplay d = spawnPart(at, deco, i, group, light, plan);   // p est null pour un plan
            if (first == null) {
                first = d;
            }
        }
        placeBlocks(first, deco);
        if (p != null) {
            actionBar(p, msg("Décor « " + label(deco.name()) + " » posé", NamedTextColor.GREEN));
        }
    }

    /** Un morceau d'un decor (tous les morceaux sont au meme endroit, decales par leur transformation). */
    private ItemDisplay spawnPart(Location at, Deco deco, int index, String group, org.bukkit.entity.Display.Brightness light,
                                  String plan) {
        Part part = deco.parts().get(index);
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("blockoxia", part.model()));
        item.setItemMeta(meta);
        return at.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setItemStack(item);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setViewRange((float) Math.max(2.0, 1.5 * deco.scale()));
            double[] off = part.offset();
            if (part.rot() != null) {                     // un morceau oriente : sa rotation et sa place (en blocs)
                float s = (float) deco.scale();
                float[] r = part.rot();
                e.setTransformation(new Transformation(new Vector3f((float) off[0], (float) off[1], (float) off[2]),
                        new Quaternionf(r[0], r[1], r[2], r[3]), new Vector3f(s, s, s), new Quaternionf()));
            } else if (deco.scale() != 1.0 || off[0] != 0 || off[1] != 0 || off[2] != 0) {
                float s = (float) deco.scale();
                e.setTransformation(new Transformation(new Vector3f((float) off[0], (float) off[1], (float) off[2]),
                        new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
            }
            if (light != null) {
                e.setBrightness(light);
            }
            e.getPersistentDataContainer().set(lightKey, PersistentDataType.INTEGER, 1);
            e.setPersistent(true);
            PersistentDataContainer pdc = e.getPersistentDataContainer();
            pdc.set(nameKey, PersistentDataType.STRING, deco.name());
            pdc.set(partKey, PersistentDataType.INTEGER, index);
            pdc.set(groupKey, PersistentDataType.STRING, group);
            if (plan != null) {
                pdc.set(planKey, PersistentDataType.STRING, plan);
            }
            if (deco.walk() != null) {
                anim.mark(e, at);                     // le marcheur part de la et y revient
            }
        });
    }

    /** Un decor pose AVANT qu'il gagne des morceaux (les lampadaires du 02/12, passes de 3 a 5 blocs) : on ajoute les
     * morceaux qui manquent et on refait ses barrieres et sa lumiere. Sinon il faudrait tous les retirer et reposer. */
    private void completeParts(ItemDisplay first) {
        if (!first.isValid() || !first.getChunk().isEntitiesLoaded()) {
            return;                                       // le chunk est reparti : on verra au prochain chargement
        }
        PersistentDataContainer pdc = first.getPersistentDataContainer();
        Deco deco = decos.get(pdc.get(nameKey, PersistentDataType.STRING));
        String group = pdc.get(groupKey, PersistentDataType.STRING);
        if (deco == null || group == null || deco.parts().size() <= 1) {
            return;
        }
        boolean[] have = new boolean[deco.parts().size()];
        have[0] = true;
        for (Entity e : first.getNearbyEntities(1, 1, 1)) {
            if (e instanceof ItemDisplay d && group.equals(d.getPersistentDataContainer().get(groupKey, PersistentDataType.STRING))) {
                int i = partOf(d);
                if (i >= 0 && i < have.length) {
                    have[i] = true;
                }
            }
        }
        boolean added = false;
        for (int i = 1; i < have.length; i++) {
            if (!have[i]) {
                spawnPart(first.getLocation(), deco, i, group, first.getBrightness(), pdc.get(planKey, PersistentDataType.STRING));
                added = true;
            }
        }
        if (added) {
            clearBlocks(first);
            placeBlocks(first, deco);
            plugin.getLogger().info("Decor complete (morceaux ajoutes) : " + deco.name());
        }
    }

    // ---------- les plans : une liste de decors poses d'un coup (et retires d'un coup) ----------

    private final NamespacedKey planKey = new NamespacedKey("blockoxia", "deco_plan");

    /** plans/<nom>.yml : monde, puis decors : [[decor, x, y, z, yaw], ...] (x y z : le bloc des pieds). */
    private String runPlan(String name) {
        File file = new File(plugin.getDataFolder(), "plans/" + name + ".yml");
        if (!file.exists()) {
            return "Plan introuvable : " + file.getPath();
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        World w = Bukkit.getWorld(yml.getString("monde", "hub"));
        if (w == null) {
            return "Monde introuvable pour le plan " + name;
        }
        removePlan(name);                                       // reposer un plan remplace l'ancien, jamais en double
        int ok = 0, unknown = 0;
        for (Object o : yml.getList("decors", List.of())) {
            if (!(o instanceof List<?> row) || row.size() < 5) {
                continue;
            }
            Deco deco = decos.get(String.valueOf(row.get(0)));
            if (deco == null) {
                unknown++;
                continue;
            }
            Block feet = w.getBlockAt((int) num(row.get(1), 0), (int) num(row.get(2), 0), (int) num(row.get(3), 0));
            placeAt(null, feet, (float) num(row.get(4), 0), deco, name);
            ok++;
        }
        return "Plan " + name + " : " + ok + " decors poses" + (unknown > 0 ? ", " + unknown + " decors inconnus" : "");
    }

    private String removePlan(String name) {
        File file = new File(plugin.getDataFolder(), "plans/" + name + ".yml");
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        World w = Bukkit.getWorld(yml.getString("monde", "hub"));
        if (w == null) {
            return "Monde introuvable pour le plan " + name;
        }
        // on charge chaque chunk du plan et ses entites (getEntities les charge aussi) pour retrouver ses decors
        java.util.Set<Long> chunks = new java.util.HashSet<>();
        for (Object o : yml.getList("decors", List.of())) {
            if (o instanceof List<?> row && row.size() >= 5) {
                // les chunks voisins aussi : un gobelin qui marche a pu changer de chunk
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        chunks.add(((long) (((int) num(row.get(1), 0) >> 4) + dx) << 32)
                                | ((((int) num(row.get(3), 0) >> 4) + dz) & 0xFFFFFFFFL));
                    }
                }
            }
        }
        int n = 0;
        for (long c : chunks) {
            for (Entity e : w.getChunkAt((int) (c >> 32), (int) c).getEntities()) {
                if (e instanceof ItemDisplay d
                        && name.equals(d.getPersistentDataContainer().get(planKey, PersistentDataType.STRING))) {
                    clearBlocks(d);
                    d.remove();
                    n++;
                }
            }
        }
        return "Plan " + name + " : " + n + " morceaux retires";
    }

    // ---------- du repere du modele (unites de Blockbench) au monde, et retour ----------

    /** Un point du modele (unites de Blockbench) dans le monde : centre 8, 8, 8 sur l'entite, tourne et agrandi.
     * Le jeu fait faire un DEMI-TOUR a chaque item display avant son yaw (DisplayRenderer$ItemDisplayRenderer :
     * rotate(YP, pi), lu dans le client 26.3) : x et z du modele sont donc en miroir. Consequence : le devant d'un
     * decor (son nord) regarde dans la direction de son yaw. */
    private static Location toWorld(Location c, double mx, double my, double mz, double scale) {
        double rad = Math.toRadians(c.getYaw());
        double x = (8 - mx) / 16 * scale, y = (my - 8) / 16 * scale, z = (8 - mz) / 16 * scale;
        return new Location(c.getWorld(), c.getX() + x * Math.cos(rad) - z * Math.sin(rad), c.getY() + y,
                c.getZ() + x * Math.sin(rad) + z * Math.cos(rad));
    }

    /** Un point du monde ramene dans le repere du modele (l'inverse de toWorld). */
    private static double[] toModel(Location c, double wx, double wy, double wz, double scale) {
        double rad = Math.toRadians(c.getYaw());
        double cos = Math.cos(rad), sin = Math.sin(rad);
        double x = wx - c.getX(), y = wy - c.getY(), z = wz - c.getZ();
        return new double[]{8 - (x * cos + z * sin) / scale * 16, y / scale * 16 + 8, 8 - (-x * sin + z * cos) / scale * 16};
    }

    private static boolean inside(double[] m, double[] b) {
        return m[0] >= b[0] && m[0] <= b[3] && m[1] >= b[1] && m[1] <= b[4] && m[2] >= b[2] && m[2] <= b[5];
    }

    /** Les barrieres (chaque bloc vide dont le centre tombe dans une boite du modele) et les blocs de lumiere. */
    private void placeBlocks(ItemDisplay d, Deco deco) {
        Location c = d.getLocation();
        StringBuilder done = new StringBuilder();
        int r = (int) Math.ceil(2.5 * deco.scale()) + 1;
        // en hauteur : jusqu'en haut de la plus haute boite (le grand pilier fait 22 blocs, 02/12)
        int up = r;
        for (double[] b : deco.boxes()) {
            up = Math.max(up, (int) Math.ceil(Math.max(b[1], b[4]) / 16 * deco.scale()) + 1);
        }
        if (!deco.boxes().isEmpty()) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    for (int dy = -r; dy <= up; dy++) {
                        Block block = c.getWorld().getBlockAt(c.getBlockX() + dx, c.getBlockY() + dy, c.getBlockZ() + dz);
                        double[] m = toModel(c, block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5, deco.scale());
                        boolean in = false;
                        for (double[] b : deco.boxes()) {
                            in |= inside(m, b);
                        }
                        if (in && block.getType() == Material.AIR) {
                            block.setType(Material.BARRIER, false);
                            done.append(block.getX()).append(',').append(block.getY()).append(',').append(block.getZ()).append(';');
                        }
                    }
                }
            }
        }
        for (double[] l : deco.lights()) {
            Block block = toWorld(c, l[0], l[1], l[2], deco.scale()).getBlock();
            if (block.getType() == Material.AIR) {
                block.setType(Material.LIGHT, false);
                done.append(block.getX()).append(',').append(block.getY()).append(',').append(block.getZ()).append(';');
            }
        }
        d.getPersistentDataContainer().set(blocksKey, PersistentDataType.STRING, done.toString());
        d.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, BLOCKS_VERSION);
    }

    private void clearBlocks(ItemDisplay d) {
        String s = d.getPersistentDataContainer().get(blocksKey, PersistentDataType.STRING);
        if (s == null) {
            return;
        }
        for (String pos : s.split(";")) {
            String[] xyz = pos.split(",");
            if (xyz.length != 3) {
                continue;
            }
            Block block = d.getWorld().getBlockAt(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
            if (block.getType() == Material.BARRIER || block.getType() == Material.LIGHT) {
                block.setType(Material.AIR, false);
            }
        }
        d.getPersistentDataContainer().remove(blocksKey);
    }

    /** Tous les morceaux du decor le plus proche (a moins de 8 blocs). */
    private List<ItemDisplay> nearestGroup(Player p) {
        ItemDisplay best = null;
        double bestD = 64;
        for (Entity e : p.getNearbyEntities(8, 8, 8)) {
            if (e instanceof ItemDisplay d && d.getPersistentDataContainer().has(nameKey, PersistentDataType.STRING)) {
                double dist = d.getLocation().distanceSquared(p.getLocation());
                if (dist < bestD) {
                    bestD = dist;
                    best = d;
                }
            }
        }
        List<ItemDisplay> out = new ArrayList<>();
        if (best == null) {
            return out;
        }
        String group = best.getPersistentDataContainer().get(groupKey, PersistentDataType.STRING);
        if (group == null) {
            out.add(best);
            return out;
        }
        for (Entity e : best.getNearbyEntities(16, 16, 16)) {
            if (e instanceof ItemDisplay d && group.equals(d.getPersistentDataContainer().get(groupKey, PersistentDataType.STRING))) {
                out.add(d);
            }
        }
        out.add(best);
        out.sort((a, b) -> Integer.compare(partOf(a), partOf(b)));
        return out;
    }

    private int partOf(ItemDisplay d) {
        Integer i = d.getPersistentDataContainer().get(partKey, PersistentDataType.INTEGER);
        return i == null ? 0 : i;
    }

    // ---------- la baguette du builder (Meox, 01/12 : "un outil pour nous, taper la commande c'est chiant") ----------

    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("marche", "Étal rayé"), Map.entry("etal_sauge", "Étal sauge"), Map.entry("etal_moutarde", "Étal moutarde"),
            Map.entry("etal_sarcelle", "Étal sarcelle"), Map.entry("etal_terracotta", "Étal terracotta"),
            Map.entry("caisse_pommes", "Caisse de pommes"), Map.entry("caisse_carottes", "Caisse de carottes"),
            Map.entry("caisse_poissons", "Caisse de poissons"), Map.entry("caisse_pain", "Caisse de pain"),
            Map.entry("caisse_viande", "Caisse de viande"), Map.entry("caisse_emeraudes", "Caisse d'émeraudes"),
            Map.entry("sacs", "Sacs"), Map.entry("tonneau", "Tonneau"), Map.entry("botte_paille", "Botte de paille"),
            Map.entry("portant", "Portant de vêtements"), Map.entry("mannequin", "Mannequin"), Map.entry("panneau", "Panneau"),
            Map.entry("fanion", "Fanion"), Map.entry("lampadaire", "Lampadaire"), Map.entry("pot_fleurs", "Pot de fleurs"),
            Map.entry("buisson", "Buisson"), Map.entry("jardiniere", "Jardinière"), Map.entry("fleurs", "Fleurs"),
            Map.entry("touffe", "Herbes hautes"), Map.entry("lierre", "Lierre"), Map.entry("arbre", "Arbre"),
            Map.entry("cerisier", "Cerisier"), Map.entry("arche_entree", "Arche d'entrée (grande)"),
            Map.entry("borne_pont", "Borne de pont"), Map.entry("arche_dessous", "Arche sous le pont (pend)"),
            Map.entry("pilier_pont", "Pilier (pend, s'empile)"), Map.entry("pilier_pied", "Pied de pilier (pend)"),
            Map.entry("chaine_lanterne", "Chaîne et lanterne (pend)"), Map.entry("lianes_pont", "Lianes (pendent)"),
            Map.entry("guirlande", "Guirlande de fanions"), Map.entry("guirlande_large", "Guirlande (grande)"),
            Map.entry("rambarde_corde", "Rambarde en corde"), Map.entry("cristal_rouge", "Cristal d'émeraude rouge"),
            Map.entry("grand_pilier", "Grand pilier (arche, 22 blocs)"),
            Map.entry("lierre_mur", "Lierre de mur"), Map.entry("lierre_pendant", "Lierre qui pend (sous un rebord)"), Map.entry("lierre_bloc", "Lierre autour d'un bloc"), Map.entry("buisson_azalee", "Buisson d'azalée fleuri"), Map.entry("buisson_automne", "Buisson d'automne"), Map.entry("buisson_cerisier", "Buisson de cerisier"), Map.entry("fougere", "Fougère"), Map.entry("touffe_fleurs", "Touffe de fleurs"), Map.entry("herbes_hautes", "Herbes hautes"), Map.entry("mousse_sol", "Tapis de mousse"), Map.entry("lianes_baies", "Lianes à baies (pendent)"), Map.entry("plante_pot", "Plante en pot"),
            Map.entry("reverbere_fer", "Réverbère en fer forgé"), Map.entry("lampadaire_bois", "Lampadaire rustique (bois)"), Map.entry("lampadaire_quartz", "Lampadaire de quartz"), Map.entry("lampadaire_cuivre", "Lampadaire de cuivre"), Map.entry("lanterne_jardin", "Lanterne de jardin (pierre)"), Map.entry("panneau_spawn", "Panneau géant BLOCKOXIA (plan)"), Map.entry("enseigne_survie", "Enseigne Survie (plan)"), Map.entry("enseigne_creatif", "Enseigne Créatif (plan)"), Map.entry("enseigne_prison", "Enseigne Prison (plan)"), Map.entry("enseigne_faction", "Enseigne Faction (plan)"),
            Map.entry("coffre_commun", "Coffre commun"), Map.entry("coffre_rare", "Coffre rare"),
            Map.entry("coffre_legendaire", "Coffre légendaire"), Map.entry("coffre_peu_commun", "Coffre peu commun"),
            Map.entry("coffre_epique", "Coffre épique"), Map.entry("coffre_mythique", "Coffre mythique"),
            Map.entry("coffre_celeste", "Coffre céleste (flotte, rubis qui tournent)"),
            Map.entry("lucky_box", "Lucky box (néon)"), Map.entry("lucky_or", "Lucky box or"),
            Map.entry("lucky_glace", "Lucky box glace"), Map.entry("lucky_nuit", "Lucky box nuit"),
            Map.entry("lucky_cadeau", "Lucky box cadeau de Noël"), Map.entry("cle_commun", "Clé commune (tourne)"), Map.entry("cle_peu_commun", "Clé peu commune (tourne)"),
            Map.entry("cle_rare", "Clé rare (tourne)"), Map.entry("cle_epique", "Clé épique (tourne)"),
            Map.entry("cle_legendaire", "Clé légendaire (tourne)"), Map.entry("cle_mythique", "Clé mythique (tourne)"), Map.entry("portail_survie", "Portail Survie"),
            Map.entry("portail_creatif", "Portail Créatif"), Map.entry("portail_prison", "Portail Prison"), Map.entry("trou_survie", "Trou de lumière (Survie)"),
            Map.entry("trou_creatif", "Trou de lumière (Créatif)"),
            Map.entry("nain_mineur", "Nain mineur (pioche)"), Map.entry("nain_forgeron", "Nain forgeron (enclume)"),
            Map.entry("nain_cartographe", "Nain cartographe (carte)"), Map.entry("nain_garde", "Nain garde (hallebarde)"),
            Map.entry("nain_archer", "Nain archer (arc)"), Map.entry("nain_explorateur", "Nain explorateur (lanterne)"),
            Map.entry("nain_alchimiste", "Naine alchimiste (fiole)"), Map.entry("nain_mecanicien", "Nain mécanicien (clé)"),
            Map.entry("nain_lanternier", "Nain lanternier (lampe frontale)"), Map.entry("nain_noble", "Nain noble (bras croisés)"),
            // le pack mapping (01/12)
            Map.entry("colonne_base", "Colonne : base"), Map.entry("colonne_fut", "Colonne : fût (s'empile)"),
            Map.entry("colonne_chapiteau", "Colonne : chapiteau"), Map.entry("pilier_quartz", "Pilier en quartz (s'empile)"),
            Map.entry("pilier_pierre", "Pilier en pierre (s'empile)"),
            Map.entry("tapis_escalier", "Tapis d'escalier (clic sur une marche)"), Map.entry("tapis", "Tapis rouge"),
            Map.entry("rampe_escalier_gauche", "Rampe d'escalier, à gauche (clic sur une marche)"),
            Map.entry("rampe_escalier_droite", "Rampe d'escalier, à droite (clic sur une marche)"),
            Map.entry("balustrade", "Balustrade"), Map.entry("balustrade_poteau", "Poteau de balustrade"),
            Map.entry("balustrade_angle", "Balustrade : angle"), Map.entry("balustrade_pilier", "Balustrade : pilier plat"),
            Map.entry("socle_mur", "Socle de mur (clic sur le mur)"), Map.entry("corniche", "Corniche (clic sur le mur)"),
            Map.entry("pilastre_mur", "Pilastre (clic sur le mur)"), Map.entry("console_mur", "Console de balcon (clic sur le mur)"),
            Map.entry("contrefort", "Contrefort (clic sur le mur)"), Map.entry("lanterne_murale", "Lanterne murale (clic sur le mur)"),
            Map.entry("arche_porte", "Porte en arche (3 × 3)"),
            // les panneaux des modes (01/12)
            Map.entry("panneau_faction", "Panneau FACTION"), Map.entry("panneau_prison", "Panneau PRISON"),
            Map.entry("panneau_creatif", "Panneau CRÉATIF"), Map.entry("panneau_survival", "Panneau SURVIVAL"),
            Map.entry("sapin", "Grand sapin (12 blocs)"), Map.entry("buisson_rond", "Buisson rond"));

    private static String label(String name) {
        String l = LABELS.get(name);
        return l != null ? l : Character.toUpperCase(name.charAt(0)) + name.substring(1).replace('_', ' ');
    }

    private final NamespacedKey wandKey = new NamespacedKey("blockoxia", "baguette_builder");
    private final Map<UUID, String> chosen = new java.util.HashMap<>();
    private final Map<UUID, Long> lastUse = new java.util.HashMap<>();

    private ItemStack wand(String selected) {
        ItemStack item = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("✦ Baguette du builder" + (selected == null ? "" : " : " + label(selected)),
                NamedTextColor.GOLD).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Clic droit dans le vide : choisir un décor", NamedTextColor.GRAY),
                Component.text("Clic droit sur un bloc : le poser", NamedTextColor.GRAY),
                Component.text("Accroupi + clic droit : le tourner", NamedTextColor.GRAY),
                Component.text("Clic gauche : le retirer", NamedTextColor.GRAY)));
        meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
        meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isWand(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    /** Le decor que vise le joueur : celui dont une barriere est touchee, sinon le plus proche du point vise. */
    private List<ItemDisplay> targetGroup(Player p) {
        Block hit = p.getTargetBlockExact(8);
        Location point = hit != null ? hit.getLocation().add(0.5, 0.5, 0.5)
                : p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(4));
        ItemDisplay best = null;
        double bestD = 9;
        for (Entity e : point.getWorld().getNearbyEntities(point, 5, 5, 5)) {
            if (!(e instanceof ItemDisplay d) || !d.getPersistentDataContainer().has(nameKey, PersistentDataType.STRING)) {
                continue;
            }
            String blocks = d.getPersistentDataContainer().get(blocksKey, PersistentDataType.STRING);
            if (hit != null && blocks != null && blocks.contains(hit.getX() + "," + hit.getY() + "," + hit.getZ() + ";")) {
                best = d;
                break;
            }
            double dist = d.getLocation().distanceSquared(point);
            if (dist < bestD) {
                bestD = dist;
                best = d;
            }
        }
        List<ItemDisplay> out = new ArrayList<>();
        if (best == null) {
            return out;
        }
        String group = best.getPersistentDataContainer().get(groupKey, PersistentDataType.STRING);
        out.add(best);
        if (group != null) {
            for (Entity e : best.getNearbyEntities(16, 16, 16)) {
                if (e instanceof ItemDisplay d && group.equals(d.getPersistentDataContainer().get(groupKey, PersistentDataType.STRING))) {
                    out.add(d);
                }
            }
        }
        out.sort((a, b) -> Integer.compare(partOf(a), partOf(b)));
        return out;
    }

    private void remove(List<ItemDisplay> group) {
        for (ItemDisplay d : group) {
            clearBlocks(d);
            d.remove();
        }
    }

    /** Le pas de rotation de chaque joueur (Meox, 01/12 : "tourner de 15 en 15, ou de 45") : /deco pas 15|45|90. */
    private final Map<UUID, Integer> turnStep = new java.util.HashMap<>();

    /** Un message d'action : la barre de niveau du hub (NiveauHud) lui laisse la place 2,5 secondes. */
    private static void actionBar(Player p, Component message) {
        fr.blockox.niveaux.NiveauHud.pause(p, 2500);
        p.sendActionBar(message);
    }

    private static int parseOr(String text, int fallback) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private int stepOf(Player p) {
        return turnStep.getOrDefault(p.getUniqueId(), 15);
    }

    private void turn(List<ItemDisplay> group) {
        turn(group, 90);
    }

    /** Tourne un decor de "degrees" (negatif : dans l'autre sens) ; ses barrieres suivent. Rend son nouvel angle. */
    private int turn(List<ItemDisplay> group, int degrees) {
        float yaw = 0;
        for (ItemDisplay d : group) {
            clearBlocks(d);
            yaw = Math.round(d.getYaw() + degrees);
            d.setRotation(yaw, 0);
        }
        Deco deco = decos.get(group.get(0).getPersistentDataContainer().get(nameKey, PersistentDataType.STRING));
        if (deco != null) {
            placeBlocks(group.get(0), deco);
        }
        return Math.floorMod(Math.round(yaw), 360);
    }

    /** La palette : un coffre avec un decor par case, son vrai modele 3D en icone. En PAGES de 45 (01/12 : plus de 54
     * decors, les derniers n'apparaissaient plus) ; la ligne du bas sert a tourner les pages. */
    private static final class Palette implements org.bukkit.inventory.InventoryHolder {
        private org.bukkit.inventory.Inventory inv;
        private final List<String> names = new ArrayList<>();
        private int page;
        private int pages;

        @Override
        public org.bukkit.inventory.Inventory getInventory() {
            return inv;
        }
    }

    private static final int PER_PAGE = 45, PREV_SLOT = 45, NEXT_SLOT = 53;

    /** Les decors qui pendent sous un pont : on les pose en visant le dessous d'un bloc. */
    private static final java.util.Set<String> HANGING = java.util.Set.of("arche_dessous", "pilier_pont", "pilier_pied",
            "chaine_lanterne", "lianes_pont");

    private void openPalette(Player p) {
        openPalette(p, 0);
    }

    private ItemStack button(Material material, String text) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(text, NamedTextColor.YELLOW)
                .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        item.setItemMeta(meta);
        return item;
    }

    private void openPalette(Player p, int page) {
        Palette pal = new Palette();
        pal.pages = Math.max(1, (decos.size() + PER_PAGE - 1) / PER_PAGE);
        pal.page = Math.max(0, Math.min(page, pal.pages - 1));
        pal.inv = Bukkit.createInventory(pal, 54, Component.text("Choisis un décor · page " + (pal.page + 1) + "/"
                + pal.pages, NamedTextColor.DARK_GRAY));
        if (pal.page > 0) {
            pal.inv.setItem(PREV_SLOT, button(Material.ARROW, "◀ Page précédente"));
        }
        if (pal.page < pal.pages - 1) {
            pal.inv.setItem(NEXT_SLOT, button(Material.ARROW, "Page suivante ▶"));
        }
        int index = -1;
        for (Deco deco : decos.values()) {
            index++;
            if (index < pal.page * PER_PAGE) {
                continue;
            }
            if (pal.names.size() >= PER_PAGE) {
                break;
            }
            ItemStack icon = new ItemStack(Material.PAPER);
            ItemMeta meta = icon.getItemMeta();
            meta.setItemModel(new NamespacedKey("blockoxia", deco.parts().get(deco.parts().size() - 1).model()));
            boolean on = deco.name().equals(chosen.get(p.getUniqueId()));
            meta.displayName(Component.text(label(deco.name()), on ? NamedTextColor.GREEN : NamedTextColor.WHITE)
                    .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            if (deco.parts().stream().anyMatch(x -> x.anim() != null)) {
                lore.add(Component.text("✦ animé", NamedTextColor.AQUA));
            }
            if (deco.particle() != null) {
                lore.add(Component.text("✦ feuilles qui tombent", NamedTextColor.AQUA));
            }
            lore.add(Component.text(on ? "Choisi" : "Clic : le choisir", NamedTextColor.GRAY));
            meta.lore(lore);
            icon.setItemMeta(meta);
            pal.inv.setItem(pal.names.size(), icon);
            pal.names.add(deco.name());
        }
        p.openInventory(pal.inv);
    }

    private final class BuilderWand implements org.bukkit.event.Listener {
        @org.bukkit.event.EventHandler
        public void onUse(org.bukkit.event.player.PlayerInteractEvent e) {
            Player p = e.getPlayer();
            if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND || !isWand(p.getInventory().getItemInMainHand())) {
                return;
            }
            e.setCancelled(true);
            if (!p.hasPermission(PERMISSION)) {
                return;
            }
            // UN clic du joueur peut arriver DEUX fois (le jeu renvoie "utiliser l'objet" quand on annule le clic sur le
            // bloc, et ce second rayon touche la barriere du decor qu'on vient de poser : vu le 01/12, deux arbres
            // colles) : on ignore ce qui arrive moins de 0,3 s apres la derniere action.
            long now = System.currentTimeMillis();
            Long before = lastUse.put(p.getUniqueId(), now);
            if (before != null && now - before < 300) {
                return;
            }
            org.bukkit.event.block.Action a = e.getAction();
            boolean right = a == org.bukkit.event.block.Action.RIGHT_CLICK_AIR || a == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK;
            if (p.isSneaking()) {                     // accroupi : clic droit tourne d'un pas, clic gauche dans l'autre sens
                List<ItemDisplay> group = targetGroup(p);
                if (group.isEmpty()) {
                    actionBar(p, msg("Vise un décor pour le tourner", NamedTextColor.RED));
                } else {
                    int step = stepOf(p);
                    int angle = turn(group, right ? step : -step);
                    actionBar(p, msg("Décor tourné : " + angle + "°  (pas de " + step + "° · /deco pas 15, 45 ou 90)",
                            NamedTextColor.GREEN));
                }
                return;
            }
            if (!right) {                                               // clic gauche : retirer le decor vise
                List<ItemDisplay> group = targetGroup(p);
                if (group.isEmpty()) {
                    actionBar(p, msg("Vise un décor pour le retirer", NamedTextColor.RED));
                } else {
                    remove(group);
                    actionBar(p, msg("Décor retiré", NamedTextColor.YELLOW));
                }
                return;
            }
            String name = chosen.get(p.getUniqueId());
            if (a == org.bukkit.event.block.Action.RIGHT_CLICK_AIR || name == null || e.getClickedBlock() == null) {
                openPalette(p);
                return;
            }
            Deco deco = decos.get(name);
            if (deco == null) {
                openPalette(p);
                return;
            }
            // les decors qui PENDENT (sous un pont) se posent en cliquant le DESSOUS d'un bloc : poses sur le sol, ils
            // s'enfoncaient dedans (Meox, 01/12 : "ca pose DANS LE SOL")
            if (HANGING.contains(deco.name()) && e.getBlockFace() != org.bukkit.block.BlockFace.DOWN) {
                actionBar(p, msg("Ce décor pend : vise le DESSOUS d'un bloc (sous un pont) pour le poser.",
                        NamedTextColor.RED));
                return;
            }
            Block feet = e.getClickedBlock().getRelative(e.getBlockFace());
            float yaw = Math.round(p.getLocation().getYaw() / 90f) * 90f;
            placeAt(p, feet, yaw + 180, deco);   // le devant du decor (son yaw) vers le joueur
        }

        @org.bukkit.event.EventHandler
        public void onPick(org.bukkit.event.inventory.InventoryClickEvent e) {
            if (!(e.getInventory().getHolder() instanceof Palette pal)) {
                return;
            }
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player p)) {
                return;
            }
            int slot = e.getRawSlot();
            if ((slot == PREV_SLOT && pal.page > 0) || (slot == NEXT_SLOT && pal.page < pal.pages - 1)) {
                int to = pal.page + (slot == NEXT_SLOT ? 1 : -1);
                Bukkit.getScheduler().runTask(plugin, () -> openPalette(p, to));   // rouvrir apres le clic
                return;
            }
            if (slot < 0 || slot >= pal.names.size()) {
                return;
            }
            String name = pal.names.get(e.getRawSlot());
            chosen.put(p.getUniqueId(), name);
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (isWand(hand)) {
                p.getInventory().setItemInMainHand(wand(name));
            }
            p.closeInventory();
            actionBar(p, msg("Choisi : " + label(name) + " · clic droit sur un bloc pour le poser", NamedTextColor.GREEN));
        }

        @org.bukkit.event.EventHandler(ignoreCancelled = true)
        public void onBreak(org.bukkit.event.block.BlockBreakEvent e) {
            if (isWand(e.getPlayer().getInventory().getItemInMainHand())) {
                e.setCancelled(true);                                  // la baguette ne casse jamais de bloc
            }
        }
    }

    // ---------- l'animation et les particules ----------

    private void tick() {
        double now = System.currentTimeMillis() / 1000.0 + STEP / 20.0;      // la pose a atteindre a la fin du pas
        for (World w : Bukkit.getWorlds()) {
            if (w.getPlayers().isEmpty()) {
                continue;
            }
            for (ItemDisplay d : w.getEntitiesByClass(ItemDisplay.class)) {
                String name = d.getPersistentDataContainer().get(nameKey, PersistentDataType.STRING);
                Deco deco = name == null ? null : decos.get(name);
                if (deco == null) {
                    continue;
                }
                int index = partOf(d);
                Part part = index < deco.parts().size() ? deco.parts().get(index) : null;
                if (part != null && part.bone() != null && (deco.clip() != null || deco.walk() != null)) {
                    // anime par images cles (les gobelins) : DecoAnimation s'en charge, a chaque tick
                    String g = d.getPersistentDataContainer().get(groupKey, PersistentDataType.STRING);
                    anim.track(d, g != null ? g : d.getUniqueId().toString(), part.bone(), deco.scale(), deco.clip(),
                            deco.walk());
                    continue;
                }
                boolean animated = part != null && part.anim() != null;
                boolean leaves = index == 0 && deco.particle() != null;
                if (!animated && !leaves) {
                    continue;
                }
                if (d.getLocation().getNearbyPlayers(48).isEmpty()) {
                    continue;
                }
                if (animated) {
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(STEP);
                    // la phase vient du GROUPE (le decor entier), pas de l'entite : ses morceaux bougent ensemble
                    String g = d.getPersistentDataContainer().get(groupKey, PersistentDataType.STRING);
                    int seed = g != null ? g.hashCode() : d.getUniqueId().hashCode();
                    d.setTransformation(pose(part, now + (seed & 1023) / 97.0, deco.scale()));
                }
                if (leaves) {
                    double want = deco.perSecond() * STEP / 20.0;
                    int n = (int) want + (random.nextDouble() < want - (int) want ? 1 : 0);
                    double[] z = deco.zone();
                    for (int k = 0; k < n; k++) {
                        Location at = toWorld(d.getLocation(), z[0] + random.nextDouble() * (z[3] - z[0]),
                                z[1] + random.nextDouble() * (z[4] - z[1]), z[2] + random.nextDouble() * (z[5] - z[2]),
                                deco.scale());
                        Class<?> type = deco.particle().getDataType();
                        if (type == Color.class) {
                            w.spawnParticle(deco.particle(), at, 1, 0, 0, 0, 0, deco.color());
                        } else if (type == Void.class) {
                            w.spawnParticle(deco.particle(), at, 1, 0, 0, 0, 0);
                        }
                    }
                }
            }
        }
    }

    /** La pose d'un morceau anime au temps t : une rotation autour d'un pivot (balance, tourne) ou une hauteur (flotte). */
    private static Transformation pose(Part part, double t, double scale) {
        double phase = t / part.period() * Math.PI * 2;
        if (part.rot() != null) {
            // un morceau oriente (un maillon de chaine) : tout le decor tourne autour de l'axe (ex. la droite entre les
            // deux bouts de la chaine : ses accroches ne bougent pas, son ventre se balance)
            float a = "balance".equals(part.anim()) ? (float) Math.toRadians(part.amplitude() * Math.sin(phase)) : 0f;
            double[] ax = part.axisVec() != null ? part.axisVec() : new double[]{0, 1, 0};
            double[] c = part.center() != null ? part.center() : new double[]{0, 0, 0};
            Vector3f axis = new Vector3f((float) ax[0], (float) ax[1], (float) ax[2]).normalize();
            Quaternionf q = new Quaternionf().fromAxisAngleRad(axis.x, axis.y, axis.z, a);
            float[] r = part.rot();
            Quaternionf rot = new Quaternionf(q).mul(new Quaternionf(r[0], r[1], r[2], r[3]));
            Vector3f center = new Vector3f((float) c[0], (float) c[1], (float) c[2]);
            Vector3f tr = new Vector3f((float) part.offset()[0], (float) part.offset()[1], (float) part.offset()[2]).sub(center);
            q.transform(tr).add(center);
            float s = (float) scale;
            return new Transformation(tr, rot, new Vector3f(s, s, s), new Quaternionf());
        }
        Quaternionf q = new Quaternionf();
        Vector3f lift = new Vector3f();
        float a = switch (part.anim()) {
            case "balance" -> (float) Math.toRadians(part.amplitude() * Math.sin(phase));
            case "tourne" -> (float) (phase % (Math.PI * 2));
            default -> 0f;
        };
        switch (part.axis()) {
            case "x" -> q.rotationX(a);
            case "z" -> q.rotationZ(a);
            default -> q.rotationY(a);
        }
        if ("flotte".equals(part.anim())) {
            lift.set(0, (float) (part.amplitude() / 16.0 * scale * Math.sin(phase)), 0);
        }
        // tourner autour du pivot : translation = pivot - rotation(pivot) (le modele est centre sur 8, 8, 8, agrandi,
        // et retourne par le jeu : x et z en miroir, voir toWorld)
        float s = (float) scale;
        Vector3f pivot = new Vector3f((float) ((8 - part.pivot()[0]) / 16) * s, (float) ((part.pivot()[1] - 8) / 16) * s,
                (float) ((8 - part.pivot()[2]) / 16) * s);
        Vector3f turned = q.transform(new Vector3f(pivot));
        Vector3f translation = pivot.sub(turned).add(lift)
                .add((float) part.offset()[0], (float) part.offset()[1], (float) part.offset()[2]);
        return new Transformation(translation, q, new Vector3f(s, s, s), new Quaternionf());
    }

    // ---------- les portails : on entre dans le voile, on part dans le mode ----------

    private final Map<UUID, Long> lastPortal = new java.util.HashMap<>();

    private final class Portals implements org.bukkit.event.Listener {
        @org.bukkit.event.EventHandler(ignoreCancelled = true)
        public void onMove(org.bukkit.event.player.PlayerMoveEvent e) {
            Location to = e.getTo();
            if (e.getFrom().getBlockX() == to.getBlockX() && e.getFrom().getBlockY() == to.getBlockY()
                    && e.getFrom().getBlockZ() == to.getBlockZ()) {
                return;
            }
            Player p = e.getPlayer();
            for (Entity en : p.getNearbyEntities(8, 8, 8)) {
                if (!(en instanceof ItemDisplay d) || partOf(d) != 0) {
                    continue;
                }
                Deco deco = decos.get(d.getPersistentDataContainer().get(nameKey, PersistentDataType.STRING));
                if (deco == null || deco.portalZone().length != 6 || (deco.portal() == null && deco.portalMessage() == null)) {
                    continue;
                }
                double[] m = toModel(d.getLocation(), to.getX(), to.getY() + 0.9, to.getZ(), deco.scale());
                if (!inside(m, deco.portalZone())) {
                    continue;
                }
                long now = System.currentTimeMillis();
                Long before = lastPortal.put(p.getUniqueId(), now);
                if (before != null && now - before < 3000) {
                    return;
                }
                if (deco.portal() != null && Bukkit.getWorld(deco.portal()) != null) {
                    p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_PORTAL_TRAVEL, 0.35f, 1.4f);
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mvtp " + p.getName() + " " + deco.portal());
                } else {
                    p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.8f);
                    p.sendMessage(msg(deco.portalMessage() != null ? deco.portalMessage() : "Ce portail n'est pas encore ouvert.",
                            NamedTextColor.RED));
                    // on recule le joueur hors du voile, pour qu'il ne reste pas dedans
                    p.setVelocity(e.getFrom().toVector().subtract(to.toVector()).setY(0).normalize().multiply(0.8).setY(0.3));
                }
                return;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : decos.keySet()) {
                if (s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
            for (String s : List.of("outil", "tourner", "retirer", "pas", "plan")) {
                if (s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    private static final String DEFAULTS = """
            # Les DECORS 3D du hub : les modeles du pack (Blockoxia_Pack/modeles_deco/<nom>.json, faits dans Blockbench).
            # hauteur-centre : de combien le centre du modele est au-dessus du sol, en blocs (modele dont le sol est a
            #   y = -16 dans Blockbench : 1.5 ; a y = 0 : 0.5).
            # boite : la place ou l'on ne passe pas, en unites de Blockbench [x1, y1, z1, x2, y2, z2] (des barrieres
            #   invisibles). Sans boite : aucune barriere.
            # parties : les morceaux (un modele chacun) ; un morceau peut etre anime :
            #   animation: balance (axe x, y ou z, autour du pivot, amplitude en degres, periode en secondes),
            #   tourne (autour de y, une periode = un tour), flotte (monte et descend de "amplitude" unites).
            # particules : des feuilles qui tombent (type : CHERRY_LEAVES, TINTED_LEAVES avec couleur, PALE_OAK_LEAVES...)
            #   dans la zone [x1, y1, z1, x2, y2, z2] du modele, "par-seconde" en moyenne.
            # lumiere : des blocs de lumiere invisibles, aux points du modele donnes.
            # rev : un numero ; quand le code le monte, ce reglage est remplace par celui du code (une fois).
            # Apres un changement : redemarrer le serveur (jamais /reload).
            decors:
              marche:
                hauteur-centre: 1.5
                boite: [-15, -16, -11, 31, 12, 20]
              etal_sauge:
                hauteur-centre: 1.5
                boite: [-14, -16, -4, 30, 16, 20]
              etal_moutarde:
                hauteur-centre: 1.5
                boite: [-14, -16, -4, 30, 16, 20]
              etal_sarcelle:
                hauteur-centre: 1.5
                boite: [-14, -16, -4, 30, 16, 20]
              etal_terracotta:
                hauteur-centre: 1.5
                boite: [-14, -16, -4, 30, 16, 20]
              caisse_pommes:
                boite: [1, 0, 3, 15, 7, 13]
              caisse_carottes:
                boite: [1, 0, 3, 15, 7, 13]
              caisse_poissons:
                boite: [1, 0, 3, 15, 7, 13]
              caisse_pain:
                boite: [1, 0, 3, 15, 7, 13]
              caisse_viande:
                boite: [1, 0, 3, 15, 7, 13]
              caisse_emeraudes:
                boite: [1, 0, 3, 15, 7, 13]
              sacs:
                boite: [1, 0, 1, 15, 12, 15]
              tonneau:
                boite: [3, 0, 3, 13, 14, 13]
              botte_paille:
                boite: [1, 0, 3, 15, 9, 13]
              portant:
                boite: [0, 0, 3, 16, 18, 13]
              mannequin:
                boite: [4, 0, 4, 12, 21, 12]
              panneau:
                boite: [1, 0, 7, 3, 28, 9]
                parties:
                  - modele: panneau_potence
                  - {modele: panneau_planche, animation: balance, axe: x, pivot: [8.8, 25, 8], amplitude: 8, periode: 3}
              fanion:
                boite: [5, 0, 5, 11, 30, 11]
                parties:
                  - modele: fanion_mat
                  - {modele: fanion_drapeau, animation: balance, axe: y, pivot: [8, 25, 8], amplitude: 14, periode: 2.4}
              lampadaire:
                hauteur-centre: 1.5
                boite: [4, -16, 4, 12, 30, 12]
                lumiere: [[8, 24.5, 8]]
              pot_fleurs:
                boite: [4, 0, 4, 12, 7, 12]
              buisson:
                boite: [1, 0, 1, 15, 12, 15]
              jardiniere:
                boite: [-7, 0, 4, 23, 6, 12]
              fleurs:
                animation: balance
                axe: x
                pivot: [8, 0, 8]
                amplitude: 3
                periode: 3.5
              touffe:
                animation: balance
                axe: z
                pivot: [8, 0, 8]
                amplitude: 4
                periode: 3
              lierre:
                animation: balance
                axe: x
                pivot: [8, 16, 0.5]
                amplitude: 3
                periode: 4
              arbre:
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 14, 11]
                parties:
                  - modele: arbre_tronc
                  - {modele: arbre_feuilles, animation: balance, axe: z, pivot: [8, 8, 8], amplitude: 1.5, periode: 5}
                particules: {type: TINTED_LEAVES, couleur: [96, 160, 70], zone: [-6, 6, -6, 22, 24, 22], par-seconde: 1.5}
              cerisier:
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 14, 11]
                parties:
                  - modele: arbre_tronc
                  - {modele: cerisier_feuilles, animation: balance, axe: z, pivot: [8, 8, 8], amplitude: 1.5, periode: 5}
                particules: {type: CHERRY_LEAVES, zone: [-6, 6, -6, 22, 24, 22], par-seconde: 2}
              # le pack pont (01/12). "echelle" : pose en grand. hauteur-centre negative : le decor PEND sous le bloc
              # vise (on clique sous le bloc).
              arche_entree:
                echelle: 2.5
                hauteur-centre: 3.75
                boites: [[-16, -16, 4, -10, 26, 12], [26, -16, 4, 32, 26, 12]]
              borne_pont:
                boite: [3, 0, 3, 13, 26, 13]
                lumiere: [[8, 29.5, 8]]
              arche_dessous:
                echelle: 2
                hauteur-centre: -2
              pilier_pont:
                hauteur-centre: -0.5
                boite: [2, -16, 2, 14, 32, 14]
              pilier_pied:
                hauteur-centre: -0.5
                boite: [2, 16, 2, 14, 32, 14]
              chaine_lanterne:
                hauteur-centre: -0.5
                lumiere: [[8, 10.5, 8]]
                animation: balance
                axe: x
                pivot: [8, 32, 8]
                amplitude: 4
                periode: 3
              lianes_pont:
                hauteur-centre: -0.5
                animation: balance
                axe: x
                pivot: [8, 32, 0.5]
                amplitude: 3
                periode: 4
              guirlande:
                hauteur-centre: 1.5
                animation: balance
                axe: x
                pivot: [8, 22, 8]
                amplitude: 6
                periode: 2.5
              guirlande_large:
                echelle: 2.4
                hauteur-centre: 3.6
                parties:
                  - {modele: guirlande, animation: balance, axe: x, pivot: [8, 22, 8], amplitude: 6, periode: 2.5}
              rambarde_corde:
                boite: [-16, 0, 6, 32, 16, 10]
              # le GRAND PILIER de l'arche du temple (02/12) : 14 morceaux (Blockoxia_Pack/modeles_deco/grand_pilier.py),
              # le feuillage et les lianes se balancent ; le bras courbe part vers la droite du modele
              grand_pilier:
                hauteur-centre: 1.5
                boite: [-6, -16, -6, 22, 345, 22]
                particules: {type: TINTED_LEAVES, couleur: [110, 150, 70], zone: [-16, 321, -16, 80, 359, 32], par-seconde: 1.2}
                lumiere: [[41.3, 301.6, 8.2], [55.3, 316.2, 9.0], [57.3, 314.4, 2.7], [57.3, 318.8, 7.2]]
                parties:
                  - {modele: grand_pilier_fixe_0, decalage: [0, 0, 0]}
                  - {modele: grand_pilier_fixe_1, decalage: [0, 3, 0]}
                  - {modele: grand_pilier_fixe_2, decalage: [0, 6, 0]}
                  - {modele: grand_pilier_fixe_3, decalage: [0, 9, 0]}
                  - {modele: grand_pilier_fixe_4, decalage: [0, 12, 0]}
                  - {modele: grand_pilier_fixe_5, decalage: [0, 15, 0]}
                  - {modele: grand_pilier_fixe_6, decalage: [0, 18, 0]}
                  - {modele: grand_pilier_fixe_7, decalage: [-3, 18, 0]}
                  - {modele: grand_pilier_fixe_8, decalage: [0, 21, 0]}
                  - {modele: grand_pilier_fixe_9, decalage: [-3, 21, 0]}
                  - {modele: grand_pilier_feuilles_0, decalage: [0, 21, 0], animation: balance, axe: z, pivot: [8.0, 9.0, 8.0], amplitude: 1.5, periode: 5}
                  - {modele: grand_pilier_feuilles_1, decalage: [-3, 21, 0], animation: balance, axe: z, pivot: [-40.0, 9.0, 8.0], amplitude: 1.5, periode: 5}
                  - {modele: grand_pilier_lianes_0, decalage: [-3, 18, 0], animation: balance, axe: z, pivot: [6.8, 37.0, 8.0], amplitude: 2.5, periode: 3.5}
                  - {modele: grand_pilier_lianes_1, decalage: [-3, 21, 0], animation: balance, axe: z, pivot: [6.8, -11.0, 8.0], amplitude: 2.5, periode: 3.5}
              # les VEGETAUX (02/12) : Blockoxia_Pack/modeles_deco/vegetaux.py (en petits cubes, peints)
              lierre_mur:
                hauteur-centre: 0.5
              lierre_pendant:
                hauteur-centre: -0.5
                animation: balance
                axe: x
                pivot: [8, 32, 8]
                amplitude: 2.5
                periode: 4
              lierre_bloc:
                hauteur-centre: 0.5
              buisson_azalee:
                hauteur-centre: 0.5
                boite: [0, 0, 0, 16, 12, 16]
              buisson_automne:
                hauteur-centre: 0.5
                boite: [0, 0, 0, 16, 12, 16]
              buisson_cerisier:
                hauteur-centre: 0.5
                particules: {type: CHERRY_LEAVES, zone: [-4, 6, -4, 20, 16, 20], par-seconde: 0.8}
              fougere:
                hauteur-centre: 0.5
                animation: balance
                axe: z
                pivot: [8, 0, 8]
                amplitude: 2
                periode: 5
              touffe_fleurs:
                hauteur-centre: 0.5
              herbes_hautes:
                hauteur-centre: 0.5
                animation: balance
                axe: x
                pivot: [8, 0, 8]
                amplitude: 3
                periode: 3.5
              mousse_sol:
                hauteur-centre: 0.5
              lianes_baies:
                hauteur-centre: -0.5
                animation: balance
                axe: x
                pivot: [8, 32, 8]
                amplitude: 3
                periode: 3.5
                lumiere: [[8, 4, 8]]
              plante_pot:
                hauteur-centre: 0.5
                boite: [2, 0, 2, 14, 16, 14]
              # les 5 lampadaires peints (Meox, 02/12), en 2 morceaux (5 blocs) : la flamme brille la nuit
              reverbere_fer:
                rev: 2
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 60, 11]
                lumiere: [[18.4, 40, 8]]
                parties:
                  - {modele: reverbere_fer}
                  - {modele: reverbere_fer_haut, decalage: [0, 3, 0]}
              lampadaire_bois:
                rev: 2
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 60, 11]
                lumiere: [[-3.5, 42, 8], [19.5, 42, 8]]
                parties:
                  - {modele: lampadaire_bois}
                  - {modele: lampadaire_bois_haut, decalage: [0, 3, 0]}
              lampadaire_quartz:
                rev: 2
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 64, 11]
                lumiere: [[8, 56, 8]]
                parties:
                  - {modele: lampadaire_quartz}
                  - {modele: lampadaire_quartz_haut, decalage: [0, 3, 0]}
              lampadaire_cuivre:
                rev: 2
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 64, 11]
                lumiere: [[8, 56, 8]]
                parties:
                  - {modele: lampadaire_cuivre}
                  - {modele: lampadaire_cuivre_haut, decalage: [0, 3, 0]}
              lanterne_jardin:
                rev: 2
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 41, 11]
                lumiere: [[8, 28, 8]]
                parties:
                  - {modele: lanterne_jardin}
                  - {modele: lanterne_jardin_haut, decalage: [0, 3, 0]}
              # le panneau geant du spawn, entre les 2 grands piliers du MILIEU de l'arene (Meox, 02/12) : 29 blocs, il se
              # balance au bout de ses chaines ; rev 2 = la bonne paire de piliers (remplace la premiere version)
              panneau_spawn:
                rev: 2
                hauteur-centre: 0.5
                parties:
                  - {modele: panneau_spawn_0, decalage: [12, 12, 0], animation: balance, axe: x, pivot: [200.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_1, decalage: [9, 12, 0], animation: balance, axe: x, pivot: [152.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_2, decalage: [6, 12, 0], animation: balance, axe: x, pivot: [104.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_3, decalage: [3, 12, 0], animation: balance, axe: x, pivot: [56.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_4, decalage: [0, 12, 0], animation: balance, axe: x, pivot: [8.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_5, decalage: [-3, 12, 0], animation: balance, axe: x, pivot: [-40.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_6, decalage: [-6, 12, 0], animation: balance, axe: x, pivot: [-88.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_7, decalage: [-9, 12, 0], animation: balance, axe: x, pivot: [-136.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_8, decalage: [-12, 12, 0], animation: balance, axe: x, pivot: [-184.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_9, decalage: [-15, 12, 0], animation: balance, axe: x, pivot: [-232.0, 152.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_10, decalage: [15, 15, 0], animation: balance, axe: x, pivot: [248.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_11, decalage: [12, 15, 0], animation: balance, axe: x, pivot: [200.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_12, decalage: [9, 15, 0], animation: balance, axe: x, pivot: [152.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_13, decalage: [6, 15, 0], animation: balance, axe: x, pivot: [104.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_14, decalage: [3, 15, 0], animation: balance, axe: x, pivot: [56.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_15, decalage: [0, 15, 0], animation: balance, axe: x, pivot: [8.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_16, decalage: [-3, 15, 0], animation: balance, axe: x, pivot: [-40.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_17, decalage: [-6, 15, 0], animation: balance, axe: x, pivot: [-88.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_18, decalage: [-9, 15, 0], animation: balance, axe: x, pivot: [-136.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_19, decalage: [-12, 15, 0], animation: balance, axe: x, pivot: [-184.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_20, decalage: [-15, 15, 0], animation: balance, axe: x, pivot: [-232.0, 104.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_21, decalage: [15, 18, 0], animation: balance, axe: x, pivot: [248.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_22, decalage: [12, 18, 0], animation: balance, axe: x, pivot: [200.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_23, decalage: [9, 18, 0], animation: balance, axe: x, pivot: [152.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_24, decalage: [6, 18, 0], animation: balance, axe: x, pivot: [104.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_25, decalage: [3, 18, 0], animation: balance, axe: x, pivot: [56.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_26, decalage: [0, 18, 0], animation: balance, axe: x, pivot: [8.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_27, decalage: [-3, 18, 0], animation: balance, axe: x, pivot: [-40.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_28, decalage: [-6, 18, 0], animation: balance, axe: x, pivot: [-88.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_29, decalage: [-9, 18, 0], animation: balance, axe: x, pivot: [-136.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_30, decalage: [-12, 18, 0], animation: balance, axe: x, pivot: [-184.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_31, decalage: [-15, 18, 0], animation: balance, axe: x, pivot: [-232.0, 56.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_32, decalage: [12, 21, 0], animation: balance, axe: x, pivot: [200.0, 8.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_33, decalage: [-12, 21, 0], animation: balance, axe: x, pivot: [-184.0, 8.0, 8.0], amplitude: 2.5, periode: 4.5}
                  - {modele: panneau_spawn_34, decalage: [-15, 21, 0], animation: balance, axe: x, pivot: [-232.0, 8.0, 8.0], amplitude: 2.5, periode: 4.5}
              # les enseignes des modes, au-dessus du muret derriere chaque personnage (Meox, 02/12 : "il faut montrer
              # GRAPHIQUEMENT au joueur ou aller") : l'icone du jeu + le nom, sur la couleur de sa laine ; elles flottent
              enseigne_survie:
                hauteur-centre: 0.5
                parties:
                  - {modele: enseigne_survie_0, decalage: [3, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_survie_1, decalage: [0, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_survie_2, decalage: [-3, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_survie_3, decalage: [3, 3, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_survie_4, decalage: [0, 3, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_survie_5, decalage: [-3, 3, 0], animation: flotte, amplitude: 2, periode: 4}
              enseigne_creatif:
                hauteur-centre: 0.5
                parties:
                  - {modele: enseigne_creatif_0, decalage: [3, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_creatif_1, decalage: [0, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_creatif_2, decalage: [-3, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_creatif_3, decalage: [3, 3, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_creatif_4, decalage: [0, 3, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_creatif_5, decalage: [-3, 3, 0], animation: flotte, amplitude: 2, periode: 4}
              enseigne_prison:
                hauteur-centre: 0.5
                parties:
                  - {modele: enseigne_prison_0, decalage: [3, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_prison_1, decalage: [0, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_prison_2, decalage: [-3, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_prison_3, decalage: [3, 3, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_prison_4, decalage: [0, 3, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_prison_5, decalage: [-3, 3, 0], animation: flotte, amplitude: 2, periode: 4}
              enseigne_faction:
                hauteur-centre: 0.5
                parties:
                  - {modele: enseigne_faction_0, decalage: [3, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_faction_1, decalage: [0, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_faction_2, decalage: [-3, 0, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_faction_3, decalage: [3, 3, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_faction_4, decalage: [0, 3, 0], animation: flotte, amplitude: 2, periode: 4}
                  - {modele: enseigne_faction_5, decalage: [-3, 3, 0], animation: flotte, amplitude: 2, periode: 4}
              cristal_rouge:
                boite: [3, 0, 3, 13, 16, 13]
                lumiere: [[8, 8, 8]]
                particules: {type: END_ROD, zone: [4, 4, 4, 12, 18, 12], par-seconde: 0.8}
              # les coffres de recompense (V2, 03/12 : massifs, gros cadre de metal, comme ceux de SkySword ;
              # Blockoxia_Pack/modeles_deco/coffres_v2.py)
              coffre_commun:
                boite: [-1, 0, 1, 17, 17, 15]
              coffre_peu_commun:
                boite: [-1, 0, 1, 17, 17, 15]
              coffre_rare:
                boite: [-1, 0, 1, 17, 17, 15]
              coffre_epique:
                boite: [-1, 0, 1, 17, 17, 15]
                particules: {type: END_ROD, zone: [1, 12, 2, 15, 19, 14], par-seconde: 0.3}
              coffre_legendaire:
                boite: [-1, 0, 1, 17, 17, 15]
                particules: {type: END_ROD, zone: [1, 12, 2, 15, 19, 14], par-seconde: 0.6}
              coffre_mythique:
                boite: [-1, 0, 1, 17, 17, 15]
                particules: {type: END_ROD, zone: [1, 12, 2, 15, 19, 14], par-seconde: 1.2}
              # le COFFRE CELESTE (Meox, 04/12) : le coffre mythique qui FLOTTE, une couronne de cristaux de rubis qui
              # TOURNE autour (Blockoxia_Pack/modeles_deco/coffre_celeste.py)
              coffre_celeste:
                hauteur-centre: 1.3
                boite: [-1, 0, 1, 17, 17, 15]
                particules: {type: END_ROD, zone: [-6, 2, -6, 22, 22, 22], par-seconde: 1.5}
                parties:
                  - {modele: coffre_mythique, animation: flotte, amplitude: 1.2, periode: 3}
                  - {modele: anneau_rubis, animation: tourne, axe: y, periode: 9}
              # la lucky box : elle flotte, tourne, brille comme un neon (lumineux), et scintille. Elle se GAGNE en
              # jouant, jamais contre de l'argent reel (regles de Mojang).
              lucky_box:
                hauteur-centre: 1.0
                animation: tourne
                axe: y
                periode: 6
                lumineux: true
                lumiere: [[8, 8, 8]]
                particules: {type: END_ROD, zone: [2, 2, 2, 14, 14, 14], par-seconde: 1.5}
              lucky_or: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 6, lumineux: true, lumiere: [[8, 8, 8]], particules: {type: END_ROD, zone: [2, 2, 2, 14, 14, 14], par-seconde: 1.5}}
              lucky_glace: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 6, lumineux: true, lumiere: [[8, 8, 8]], particules: {type: END_ROD, zone: [2, 2, 2, 14, 14, 14], par-seconde: 1.5}}
              lucky_nuit: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 6, lumineux: true, lumiere: [[8, 8, 8]], particules: {type: END_ROD, zone: [2, 2, 2, 14, 14, 14], par-seconde: 1.5}}
              lucky_cadeau: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 6, lumineux: true, lumiere: [[8, 8, 8]], particules: {type: END_ROD, zone: [2, 2, 2, 14, 14, 14], par-seconde: 1.5}}
              # les cles : elles flottent et tournent (a poser au-dessus d'un coffre)
              cle_commun: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 4}
              cle_peu_commun: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 4}
              cle_rare: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 4}
              cle_epique: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 4}
              cle_legendaire: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 4}
              cle_mythique: {hauteur-centre: 1.0, animation: tourne, axe: y, periode: 4}
              # les portails : on entre dans le voile (zone-portail), on part dans le monde "portail.monde"
              portail_survie:
                echelle: 2.5
                hauteur-centre: 3.75
                boites: [[-16, -16, 4, -11, 24, 12], [27, -16, 4, 32, 24, 12]]
                particules: {type: PORTAL, zone: [-11, -14, 6, 27, 18, 10], par-seconde: 8}
                portail: {monde: survie}
                zone-portail: [-11, -14, 4, 27, 18, 12]
              portail_creatif:
                echelle: 2.5
                hauteur-centre: 3.75
                boites: [[-16, -16, 4, -11, 24, 12], [27, -16, 4, 32, 24, 12]]
                particules: {type: PORTAL, zone: [-11, -14, 6, 27, 18, 10], par-seconde: 8}
                portail: {monde: creatif}
                zone-portail: [-11, -14, 4, 27, 18, 12]
              portail_prison:
                echelle: 2.5
                hauteur-centre: 3.75
                boites: [[-16, -16, 4, -11, 24, 12], [27, -16, 4, 32, 24, 12]]
                particules: {type: PORTAL, zone: [-11, -14, 6, 27, 18, 10], par-seconde: 8}
                portail: {message: "La Prison arrive bientôt ! Suis les nouveautés sur blockoxia.com"}
                zone-portail: [-11, -14, 4, 27, 18, 12]
              # le pack MAPPING (Blockoxia_Pack/modeles_deco/mapping.py) : des pieces a l'echelle 1, qui s'empilent
              colonne_base:
                boite: [0.5, 0, 0.5, 15.5, 16, 15.5]
              colonne_fut:
                boite: [2.5, 0, 2.5, 13.5, 16, 13.5]
              colonne_chapiteau:
                boite: [0, 0, 0, 16, 16, 16]
              pilier_quartz:
                boite: [2, 0, 2, 14, 16, 14]
              pilier_pierre:
                boite: [2, 0, 2, 14, 16, 14]
              # les pieces d'escalier se dessinent dans la marche du jeu : on clique le dessus de la marche
              tapis_escalier:
                hauteur-centre: -0.5
              tapis:
                hauteur-centre: 0.5
              rampe_escalier_gauche:
                hauteur-centre: -0.5
              rampe_escalier_droite:
                hauteur-centre: -0.5
              balustrade:
                boite: [0, 0, 6, 16, 16, 10]
              balustrade_poteau:
                boite: [4, 0, 4, 12, 20, 12]
              balustrade_angle:
                boites: [[0, 0, 5, 11.5, 16, 11.5], [5, 0, 5, 11.5, 16, 16]]
              balustrade_pilier:
                boite: [4, 0, 4, 12, 16, 12]
              # les pieces murales : le dos contre le mur, on clique le mur
              socle_mur:
                hauteur-centre: 0.5
              corniche:
                hauteur-centre: 0.5
              pilastre_mur:
                hauteur-centre: 0.5
              console_mur:
                hauteur-centre: 0.5
              contrefort:
                boites: [[3, 0, 2, 13, 11, 16], [4, 16, 6, 12, 32, 16]]
              lanterne_murale:
                lumiere: [[8, 6, 9]]
              arche_porte:
                hauteur-centre: 1.5
                boites: [[-16, -16, 3, -8, 20, 13], [24, -16, 3, 32, 20, 13], [-16, 20, 3, 32, 32, 13]]
              # les panneaux des modes, le nom ecrit des deux cotes (Blockoxia_Pack/modeles_deco/panneaux.py) : 3 x 2 blocs
              panneau_faction:
                boites: [[-16, 0, 5, -7, 32, 11], [23, 0, 5, 32, 32, 11], [-11, 17, 6.7, 27, 29, 9.3]]
              panneau_prison:
                boites: [[-16, 0, 5, -7, 32, 11], [23, 0, 5, 32, 32, 11], [-11, 17, 6.7, 27, 29, 9.3]]
              panneau_creatif:
                boites: [[-16, 0, 5, -7, 32, 11], [23, 0, 5, 32, 32, 11], [-11, 17, 6.7, 27, 29, 9.3]]
              panneau_survival:
                boites: [[-16, 0, 5, -7, 32, 11], [23, 0, 5, 32, 32, 11], [-11, 17, 6.7, 27, 29, 9.3]]
              # les ARBRES (Blockoxia_Pack/modeles_deco/arbres.py) : un tronc et des cartes de feuillage transparentes ;
              # le sapin = 4 morceaux de 2 blocs empiles (decalage : 2 blocs x l'echelle 1,5 = 3)
              sapin:
                echelle: 1.5
                hauteur-centre: 0.75
                boite: [6, 0, 6, 10, 32, 10]
                parties:
                  - {modele: sapin_1}
                  - {modele: sapin_2, decalage: [0, 3, 0]}
                  - {modele: sapin_3, decalage: [0, 6, 0]}
                  - {modele: sapin_4, decalage: [0, 9, 0]}
              buisson_rond:
                echelle: 1.2
                hauteur-centre: 0.6
              # les GOBELINS (Meox, 04/12 : « mets les gobelins en jeu, il m'en faut plusieurs », puis « qu'ils
              # marchent, qu'ils tapent mieux, un IDLE ») : le gobelin du menu Echap coupe en morceaux (un par os) et
              # anime par images cles (Blockoxia_Pack/modeles_deco/gobelin_anime.py ; DecoAnimation). Echelle 1,4 = un
              # petit gobelin (la tete a 1,3 bloc, le sac d'or a 1,7).
              #   gobelin, gobelin_noel : il respire, regarde a droite, a gauche
              #   gobelin_pioche : il leve la pioche et l'abat sur un ROCHER A RUBIS pose devant lui (gob_rocher, un
              #     morceau fixe ; Meox : « il faudrait qu'il mine quelque chose ») : eclats de pierre et de rubis, bruit
              #   gobelin_marche : allers-retours de "longueur" blocs devant lui ; a chaque bout il s'arrete (repos)
              gobelin:
                rev: 2
                echelle: 1.4
                hauteur-centre: 0.7
                boite: [4, 0, 3, 12, 18, 15]
                clip: repos
                parties:
                  - {modele: gob_jambes, os: jambes}
                  - {modele: gob_haut, os: haut}
                  - {modele: gob_tete, os: tete}
              gobelin_noel:
                rev: 2
                echelle: 1.4
                hauteur-centre: 0.7
                boite: [4, 0, 3, 12, 18, 15]
                clip: repos
                parties:
                  - {modele: gob_jambes, os: jambes}
                  - {modele: gob_haut, os: haut}
                  - {modele: gob_tete_noel, os: tete}
              gobelin_pioche:
                rev: 3
                echelle: 1.4
                hauteur-centre: 0.7
                boite: [4, 0, 3, 12, 18, 15]
                boites: [[4, 0, -11.5, 15.5, 7, -1.5]]
                clip: pioche
                parties:
                  - {modele: gob_jambes, os: jambes}
                  - {modele: gob_corps, os: corps}
                  - {modele: gob_bras, os: bras}
                  - {modele: gob_tete, os: tete}
                  - {modele: gob_rocher, os: rocher}
              gobelin_marche:
                rev: 2
                echelle: 1.4
                hauteur-centre: 0.7
                marche: {longueur: 6, vitesse: 0.85, pause: 3, clip: marche, repos: repos_marche}
                parties:
                  - {modele: gob_jambe_d, os: jambe_d}
                  - {modele: gob_jambe_g, os: jambe_g}
                  - {modele: gob_haut, os: haut}
                  - {modele: gob_tete, os: tete}
              # DEUX GOBELINS GUERRIERS QUI SE BATTENT (le socle de la Faction, a la place de Sire Arthus ; Meox,
              # 04/12 : « pour faire comprendre au joueur que c'est du fight faction ») : l'un frappe, l'autre pare
              # (bruit du bouclier, etincelles), puis ils echangent. Face a face sur l'axe avant-arriere du decor, a
              # 2 blocs l'un de l'autre (gobelin_combat.py).
              gobelins_combat:
                rev: 1
                echelle: 1.4
                hauteur-centre: 0.7
                clip: combat
                parties:
                  - {modele: gobc_a_jambes, os: a_jambes}
                  - {modele: gobc_a_corps, os: a_corps}
                  - {modele: gobc_a_bras_d, os: a_bras_d}
                  - {modele: gobc_a_bras_g, os: a_bras_g}
                  - {modele: gobc_a_tete, os: a_tete}
                  - {modele: gobc_b_jambes, os: b_jambes}
                  - {modele: gobc_b_corps, os: b_corps}
                  - {modele: gobc_b_bras_d, os: b_bras_d}
                  - {modele: gobc_b_bras_g, os: b_bras_g}
                  - {modele: gobc_b_tete, os: b_tete}
              # les objets du hub v2, comme la planche de GPT (Meox, 04/12) : 4 lampadaires a lanterne doree, les bacs
              # a buisson, la vasque et le pot de cypres (Blockoxia_Pack/modeles_deco/hub_objets.py)
              lampadaire_hub_bois:
                rev: 2
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 32, 11]
                lumiere: [[8, 39, 8]]
                parties:
                  - {modele: lampadaire_hub_bois}
                  - {modele: lampadaire_hub_bois_haut, decalage: [0, 3, 0]}
              lampadaire_hub_or:
                rev: 2
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 32, 11]
                lumiere: [[8, 39, 8]]
                parties:
                  - {modele: lampadaire_hub_or}
                  - {modele: lampadaire_hub_or_haut, decalage: [0, 3, 0]}
              lampadaire_hub_marbre:
                rev: 2
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 32, 11]
                lumiere: [[8, 39, 8]]
                parties:
                  - {modele: lampadaire_hub_marbre}
                  - {modele: lampadaire_hub_marbre_haut, decalage: [0, 3, 0]}
              lampadaire_hub_sombre:
                rev: 2
                hauteur-centre: 1.5
                boite: [5, -16, 5, 11, 32, 11]
                lumiere: [[8, 39, 8]]
                parties:
                  - {modele: lampadaire_hub_sombre}
                  - {modele: lampadaire_hub_sombre_haut, decalage: [0, 3, 0]}
              bac_buisson:
                rev: 2
                hauteur-centre: 1.5
                boite: [-2.5, -16, -2.5, 18.5, 15, 18.5]
                parties:
                  - {modele: bac_buisson}
              bac_fleurs:
                rev: 2
                hauteur-centre: 1.5
                boite: [-2.5, -16, -2.5, 18.5, 15, 18.5]
                parties:
                  - {modele: bac_fleurs}
              vasque_fleurs:
                rev: 2
                hauteur-centre: 1.5
                boite: [2.5, -16, 2.5, 13.5, 20.1, 13.5]
                parties:
                  - {modele: vasque_fleurs}
              # Meox, 04/12 : « plus gros le pot » (Matheo construit le hub a la main, en blocs) : x 1,5 ; le sol du modele
              # est 1,5 bloc sous son centre, donc hauteur-centre = 1,5 x l'echelle
              pot_cypres:
                rev: 3
                echelle: 1.5
                hauteur-centre: 2.25
                boite: [2, -16, 2, 14, 31.9, 14]
                parties:
                  - {modele: pot_cypres}
              # le TROU DE LUMIERE (Meox, 04/12 : « tu sautes dans le trou brillant et HOP tu es TP ») : creuser un trou
              # de 3 x 3 blocs et 4 de profondeur (le fond : un bloc plein), poser le decor sur le bloc du MILIEU, a hauteur
              # des pieds. Echelle 1,5 ; le dessus du sol du modele (y = 30) au ras des pieds : hauteur-centre =
              # -(30 - 8) x 1,5 / 16. On part quand on est tombe d'un bloc et demi (zone-portail, sous y = 22).
              trou_survie:
                echelle: 1.5
                hauteur-centre: -2.0625
                lumiere: [[8, 20, 8]]
                particules: {type: END_ROD, zone: [-6, -10, -6, 22, 14, 22], par-seconde: 2}
                portail: {monde: survie}
                zone-portail: [-8, -16, -8, 24, 22, 24]
                parties:
                  - {modele: trou_lumiere}
              trou_creatif:
                echelle: 1.5
                hauteur-centre: -2.0625
                lumiere: [[8, 20, 8]]
                particules: {type: END_ROD, zone: [-6, -10, -6, 22, 14, 22], par-seconde: 2}
                portail: {monde: creatif}
                zone-portail: [-8, -16, -8, 24, 22, 24]
                parties:
                  - {modele: trou_lumiere}
              # les NAINS A LUNETTES (Meox, 05/12, d'apres sa planche : Blockoxia_Pack/modeles_deco/nains.py) : le corps
              # fixe, la tete qui regarde a gauche et a droite (balance autour du cou), la lanterne qui se balance au
              # bout du poing. Echelle 1,4 comme les gobelins (un nain fait 1,4 bloc, la hallebarde du garde 2). rev 2 : le corps v3
              # (corps de joueur, grosse tete) remplace l'ancien nain trapu.
              nain_mineur:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                parties:
                  - {modele: nain_mineur_corps}
                  - {modele: nain_mineur_tete, animation: balance, axe: y, pivot: [8, 11, 8], amplitude: 9, periode: 5}
              nain_forgeron:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                boites: [[3.5, 0, 0.5, 11, 5.4, 4]]
                parties:
                  - {modele: nain_forgeron_corps}
                  - {modele: nain_forgeron_tete, animation: balance, axe: y, pivot: [8, 11, 8], amplitude: 7, periode: 5.6}
              nain_cartographe:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                parties:
                  - {modele: nain_cartographe_corps}
                  - {modele: nain_cartographe_tete, animation: balance, axe: x, pivot: [8, 11, 8], amplitude: 5, periode: 4.2}
              nain_garde:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                parties:
                  - {modele: nain_garde_corps}
                  - {modele: nain_garde_tete, animation: balance, axe: y, pivot: [8, 11, 8], amplitude: 12, periode: 6.4}
              nain_archer:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                parties:
                  - {modele: nain_archer_corps}
                  - {modele: nain_archer_tete, animation: balance, axe: y, pivot: [8, 11, 8], amplitude: 10, periode: 4.8}
              nain_explorateur:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                parties:
                  - {modele: nain_explorateur_corps}
                  - {modele: nain_explorateur_tete, animation: balance, axe: y, pivot: [8, 11, 8], amplitude: 9, periode: 5.2}
                  - {modele: nain_explorateur_lanterne, animation: balance, axe: x, pivot: [11.37, 6.87, 5.63], amplitude: 7, periode: 2.6}
              nain_alchimiste:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                parties:
                  - {modele: nain_alchimiste_corps}
                  - {modele: nain_alchimiste_tete, animation: balance, axe: z, pivot: [8, 11, 8], amplitude: 6, periode: 4.4}
              nain_mecanicien:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                parties:
                  - {modele: nain_mecanicien_corps}
                  - {modele: nain_mecanicien_tete, animation: balance, axe: y, pivot: [8, 11, 8], amplitude: 9, periode: 5.8}
              nain_lanternier:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                parties:
                  - {modele: nain_lanternier_corps}
                  - {modele: nain_lanternier_tete, animation: balance, axe: y, pivot: [8, 11, 8], amplitude: 9, periode: 5}
                  - {modele: nain_lanternier_lanterne, animation: balance, axe: x, pivot: [4.63, 6.87, 5.63], amplitude: 7, periode: 2.8}
              nain_noble:
                echelle: 1.4
                rev: 2
                hauteur-centre: 0.7
                boite: [5, 0, 5, 11, 17, 11]
                parties:
                  - {modele: nain_noble_corps}
                  - {modele: nain_noble_tete, animation: balance, axe: y, pivot: [8, 11, 8], amplitude: 6, periode: 7}
            """;
}
