package fr.blockox.staff;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** L'OUTIL DES DECORS (Meox, 01/12 : "on importe et on PLACE dans la map les elements, un shop, un marche"). Les modeles
 * 3D du pack (Blockoxia_Pack/modeles_deco/, faits dans Blockbench) se posent dans la map SANS MOD, par une entite
 * item_display qui affiche le modele, et des barrieres invisibles dedans pour qu'on ne passe pas au travers.
 *   /deco <nom>      : le decor apparait 3 blocs devant toi, tourne vers toi
 *   /deco tourner    : le decor le plus proche tourne d'un quart de tour
 *   /deco retirer    : enleve le decor le plus proche (et ses barrieres)
 * Les decors restent (sauvegardes avec le monde). Chaque decor a sa boite de collision dans decors.yml. */
public final class DecoTool implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = "blockoxia.dev.deco";

    private record Deco(String name, double centerHeight, double[] box) {
    }

    private final JavaPlugin plugin;
    private final NamespacedKey nameKey;
    private final NamespacedKey barriersKey;
    private final Map<String, Deco> decos = new LinkedHashMap<>();

    public DecoTool(JavaPlugin plugin) {
        this.plugin = plugin;
        this.nameKey = new NamespacedKey(plugin, "deco");
        this.barriersKey = new NamespacedKey(plugin, "deco_barrieres");
    }

    public void enable() {
        File file = new File(plugin.getDataFolder(), "decors.yml");
        if (!file.exists()) {
            try {
                Files.createDirectories(file.getParentFile().toPath());
                Files.writeString(file.toPath(), DEFAULTS, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().warning("decors.yml non cree : " + e.getMessage());
            }
        }
        ConfigurationSection s = YamlConfiguration.loadConfiguration(file).getConfigurationSection("decors");
        if (s != null) {
            for (String name : s.getKeys(false)) {
                List<Double> box = s.getDoubleList(name + ".boite");
                double[] b = box.size() == 6 ? box.stream().mapToDouble(Double::doubleValue).toArray() : new double[0];
                decos.put(name, new Deco(name, s.getDouble(name + ".hauteur-centre", 0.5), b));
            }
        }
        if (plugin.getCommand("deco") != null) {
            plugin.getCommand("deco").setExecutor(this);
            plugin.getCommand("deco").setTabCompleter(this);
        }
    }

    private static Component msg(String s, NamedTextColor c) {
        return Component.text(s, c);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Seul un joueur peut poser un decor.");
            return true;
        }
        if (!p.hasPermission(PERMISSION)) {
            p.sendMessage(msg("Réservé aux devs.", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0) {
            p.sendMessage(msg("/deco <" + String.join("|", decos.keySet()) + "> · /deco tourner · /deco retirer",
                    NamedTextColor.GOLD));
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "retirer" -> {
                ItemDisplay d = nearest(p);
                if (d == null) {
                    p.sendMessage(msg("Aucun décor à moins de 8 blocs.", NamedTextColor.RED));
                } else {
                    clearBarriers(d);
                    d.remove();
                    p.sendMessage(msg("Décor retiré.", NamedTextColor.GREEN));
                }
            }
            case "tourner" -> {
                ItemDisplay d = nearest(p);
                if (d == null) {
                    p.sendMessage(msg("Aucun décor à moins de 8 blocs.", NamedTextColor.RED));
                } else {
                    Deco deco = decos.get(d.getPersistentDataContainer().get(nameKey, PersistentDataType.STRING));
                    clearBarriers(d);
                    d.setRotation(d.getYaw() + 90, 0);
                    if (deco != null) {
                        placeBarriers(d, deco);
                    }
                    p.sendMessage(msg("Décor tourné d'un quart de tour.", NamedTextColor.GREEN));
                }
            }
            default -> {
                Deco deco = decos.get(args[0].toLowerCase());
                if (deco == null) {
                    p.sendMessage(msg("Décor inconnu. Les décors : " + String.join(", ", decos.keySet()),
                            NamedTextColor.RED));
                    return true;
                }
                place(p, deco);
            }
        }
        return true;
    }

    /** Le decor 3 blocs devant le joueur, sur le meme sol, tourne d'un quart de tour pres pour faire face au joueur. */
    private void place(Player p, Deco deco) {
        float yaw = Math.round(p.getLocation().getYaw() / 90f) * 90f;
        double rad = Math.toRadians(yaw);
        Block feet = p.getLocation().getBlock();
        int bx = feet.getX() + (int) Math.round(-Math.sin(rad) * 3);
        int bz = feet.getZ() + (int) Math.round(Math.cos(rad) * 3);
        Location at = new Location(p.getWorld(), bx + 0.5, feet.getY() + deco.centerHeight(), bz + 0.5, yaw, 0);
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("blockoxia", deco.name()));
        item.setItemMeta(meta);
        ItemDisplay d = p.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setItemStack(item);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setViewRange(2.0f);
            e.setPersistent(true);
            e.getPersistentDataContainer().set(nameKey, PersistentDataType.STRING, deco.name());
        });
        placeBarriers(d, deco);
        p.sendMessage(msg("Décor « " + deco.name() + " » posé. Pas dans le bon sens ? /deco tourner", NamedTextColor.GREEN));
    }

    /** Les barrieres : chaque bloc vide dont le centre tombe dans la boite du modele (tournee comme le decor). */
    private void placeBarriers(ItemDisplay d, Deco deco) {
        double[] b = deco.box();
        if (b.length != 6) {
            return;
        }
        Location c = d.getLocation();
        double rad = Math.toRadians(c.getYaw());
        double cos = Math.cos(rad), sin = Math.sin(rad);
        StringBuilder done = new StringBuilder();
        int r = 4;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -3; dy <= 3; dy++) {
                    Block block = c.getWorld().getBlockAt(c.getBlockX() + dx, c.getBlockY() + dy, c.getBlockZ() + dz);
                    // le centre du bloc, ramene dans le repere du modele (16 unites = 1 bloc, centre du modele = 8, 8, 8)
                    double wx = block.getX() + 0.5 - c.getX(), wy = block.getY() + 0.5 - c.getY(), wz = block.getZ() + 0.5 - c.getZ();
                    double mx = wx * cos + wz * sin, mz = -wx * sin + wz * cos;
                    double ux = mx * 16 + 8, uy = wy * 16 + 8, uz = mz * 16 + 8;
                    if (ux < b[0] || ux > b[3] || uy < b[1] || uy > b[4] || uz < b[2] || uz > b[5]) {
                        continue;
                    }
                    if (block.getType() == Material.AIR) {
                        block.setType(Material.BARRIER, false);
                        done.append(block.getX()).append(',').append(block.getY()).append(',').append(block.getZ()).append(';');
                    }
                }
            }
        }
        d.getPersistentDataContainer().set(barriersKey, PersistentDataType.STRING, done.toString());
    }

    private void clearBarriers(ItemDisplay d) {
        String s = d.getPersistentDataContainer().get(barriersKey, PersistentDataType.STRING);
        if (s == null) {
            return;
        }
        for (String pos : s.split(";")) {
            String[] xyz = pos.split(",");
            if (xyz.length != 3) {
                continue;
            }
            Block block = d.getWorld().getBlockAt(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
            if (block.getType() == Material.BARRIER) {
                block.setType(Material.AIR, false);
            }
        }
        d.getPersistentDataContainer().remove(barriersKey);
    }

    private ItemDisplay nearest(Player p) {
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
        return best;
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
            for (String s : List.of("tourner", "retirer")) {
                if (s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    private static final String DEFAULTS = """
            # Les DECORS 3D du hub : les modeles du pack (Blockoxia_Pack/modeles_deco/<nom>.json, faits dans Blockbench).
            # hauteur-centre : de combien le centre du modele est au-dessus du sol, en blocs (un modele dont le sol est a
            #   y = -16 dans Blockbench : 1.5 ; a y = 0 : 0.5).
            # boite : la place ou l'on ne doit pas passer, dans les unites de Blockbench [x1, y1, z1, x2, y2, z2] (des
            #   barrieres invisibles y sont posees). Sans boite : aucune barriere.
            # Apres un changement : redemarrer le serveur (jamais /reload).
            decors:
              marche:
                hauteur-centre: 1.5
                boite: [-15, -16, -11, 31, 12, 20]
            """;
}
