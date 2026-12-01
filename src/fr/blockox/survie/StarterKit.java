package fr.blockox.survie;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Le kit de depart GRATUIT : a sa toute premiere arrivee en Survie, le joueur recoit de quoi passer la premiere nuit.
 * Une seule fois par compte (kits.yml). Le kit PAYANT, plus gros, viendra de la boutique (Tebex). */
public final class StarterKit implements Listener {
    /** Multiverse-Inventories change l'inventaire a l'arrivee dans le monde : on attend qu'il ait fini, sinon le kit
     * part dans l'inventaire du hub. */
    private static final long AFTER_SWAP = 20L;
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8;

    private final JavaPlugin plugin;
    private final File file;
    private final Set<UUID> received = new HashSet<>();

    public StarterKit(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "kits.yml");
    }

    public void enable() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        for (String id : data.getStringList("recus")) {
            try {
                received.add(UUID.fromString(id));
            } catch (IllegalArgumentException ignored) {
                // une ligne abimee a la main : on l'ignore
            }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private void save() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("recus", received.stream().map(UUID::toString).sorted().toList());
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("kits.yml non sauvegarde : " + e.getMessage());
        }
    }

    private static boolean inSurvie(Player p) {
        return p.getWorld().getName().equals("survie");
    }

    private static ItemStack item(Material type, int amount) {
        ItemStack stack = new ItemStack(type, amount);
        stack.editMeta(meta -> meta.lore(List.of(Component.text("Kit de départ Blockoxia", TextColor.color(GRAY))
                .decoration(TextDecoration.ITALIC, false))));
        return stack;
    }

    private void maybeGive(Player p) {
        if (received.contains(p.getUniqueId()) || !inSurvie(p)) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !inSurvie(p) || received.contains(p.getUniqueId())) {
                return;
            }
            received.add(p.getUniqueId());
            save();
            ItemStack[] kit = {
                item(Material.STONE_SWORD, 1), item(Material.STONE_PICKAXE, 1), item(Material.STONE_AXE, 1),
                item(Material.STONE_SHOVEL, 1), item(Material.BREAD, 16), item(Material.TORCH, 16),
                item(Material.OAK_LOG, 16), item(Material.WHITE_BED, 1),
                item(Material.GOLDEN_SHOVEL, 1)}; // l'outil de GriefPrevention : proteger son terrain (01/12/2026)
            for (ItemStack left : p.getInventory().addItem(kit).values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), left); // inventaire plein : a ses pieds
            }
            p.showTitle(Title.title(Component.text("Bienvenue en Survie !", TextColor.color(GOLD)).decorate(TextDecoration.BOLD),
                    Component.text("Ton kit de départ est dans ton inventaire", TextColor.color(0xF2F2F6)),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(800))));
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
            // les 3 gestes a connaitre des la premiere minute : sans protection, le premier venu casse tout
            p.sendMessage(Component.text("» Protège ton terrain : ", TextColor.color(GOLD))
                    .append(Component.text("pelle en or, clic droit sur deux coins opposés.", TextColor.color(0xF2F2F6))));
            p.sendMessage(Component.text("» Ta maison : ", TextColor.color(GOLD))
                    .append(Component.text("/sethome pour la noter, /home pour y revenir.", TextColor.color(0xF2F2F6))));
            p.sendMessage(Component.text("» Rejoindre un pote : ", TextColor.color(GOLD))
                    .append(Component.text("/tpa <pseudo>.", TextColor.color(0xF2F2F6))));
        }, AFTER_SWAP);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        maybeGive(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        maybeGive(e.getPlayer());
    }
}
