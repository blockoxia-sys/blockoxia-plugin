package fr.blockox.boutique;

import fr.blockox.cosmetics.CosmeticsModule;
import fr.blockox.gems.GemsModule;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

/** LE MAGASIN EN JEU et LA RECOMPENSE DU JOUR (Meox, 01/12/2026 : "des daily rewards ; avec ces pieces le joueur peut
 * acheter des cosmetics"). La monnaie est celle du jeu (GemsModule : l'emeraude rouge a l'ecran), gagnee en jouant
 * (recompense du jour) ou achetee sur le site. Regle de Mojang : elle n'achete que du COSMETIQUE, rien qui rende plus fort.
 * Reglages (montants, prix) : plugins/Blockoxia/magasin.yml ; donnees des joueurs : magasin-joueurs.yml. */
public final class BoutiqueModule implements CommandExecutor, Listener {
    private static final int GOLD = 0xFFB320, GRAY = 0x9A9AA8, WHITE = 0xF2F2F6, GREEN = 0x55E08A, RED = 0xFF6A6A;
    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private final JavaPlugin plugin;
    private final GemsModule gems;
    private final CosmeticsModule cosmetics;
    private final File settingsFile, dataFile;
    private final List<Long> daily = new ArrayList<>();
    private final Map<String, Long> prices = new LinkedHashMap<>();
    private final Map<UUID, String> lastDay = new HashMap<>();
    private final Map<UUID, Integer> streak = new HashMap<>();
    private final Map<UUID, Set<String>> owned = new HashMap<>();

    public BoutiqueModule(JavaPlugin plugin, GemsModule gems, CosmeticsModule cosmetics) {
        this.plugin = plugin;
        this.gems = gems;
        this.cosmetics = cosmetics;
        this.settingsFile = new File(plugin.getDataFolder(), "magasin.yml");
        this.dataFile = new File(plugin.getDataFolder(), "magasin-joueurs.yml");
    }

    public void enable() {
        YamlConfiguration s = YamlConfiguration.loadConfiguration(settingsFile);
        s.options().setHeader(List.of("Le magasin en jeu et la recompense du jour de Blockoxia.",
                "recompense-jour : ce que rapporte chaque jour d'une serie (jour 1, 2, ... ; apres le dernier, on garde le dernier).",
                "prix : le prix de chaque cosmetique, dans la monnaie du jeu. Rien qui rende plus fort (regles de Mojang)."));
        s.addDefault("recompense-jour", List.of(10, 15, 20, 25, 30, 40, 60));
        s.addDefault("prix.chapeau", 300);
        s.addDefault("prix.couronne", 900);
        s.options().copyDefaults(true);
        try {
            s.save(settingsFile);
        } catch (IOException e) {
            plugin.getLogger().warning("magasin.yml non sauvegarde : " + e.getMessage());
        }
        for (Object o : s.getList("recompense-jour", List.of())) {
            daily.add(((Number) o).longValue());
        }
        var section = s.getConfigurationSection("prix");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                if (cosmetics.exists(id)) {
                    prices.put(id, section.getLong(id));
                }
            }
        }
        YamlConfiguration d = YamlConfiguration.loadConfiguration(dataFile);
        for (String key : d.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                lastDay.put(id, d.getString(key + ".jour", ""));
                streak.put(id, d.getInt(key + ".serie", 0));
                owned.put(id, new HashSet<>(d.getStringList(key + ".cosmetiques")));
            } catch (IllegalArgumentException ignored) {
                // ligne abimee a la main
            }
        }
        for (String name : List.of("recompense", "magasin")) {
            PluginCommand cmd = plugin.getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(this);
            }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private void save() {
        YamlConfiguration d = new YamlConfiguration();
        Set<UUID> ids = new HashSet<>(lastDay.keySet());
        ids.addAll(owned.keySet());
        for (UUID id : ids) {
            d.set(id + ".jour", lastDay.getOrDefault(id, ""));
            d.set(id + ".serie", streak.getOrDefault(id, 0));
            d.set(id + ".cosmetiques", new ArrayList<>(owned.getOrDefault(id, Set.of())));
        }
        try {
            d.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("magasin-joueurs.yml non sauvegarde : " + e.getMessage());
        }
    }

    private static Component text(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    // ---------- la recompense du jour ----------
    private boolean claimedToday(UUID id) {
        return LocalDate.now(PARIS).toString().equals(lastDay.get(id));
    }

    private void claim(Player p) {
        UUID id = p.getUniqueId();
        if (claimedToday(id)) {
            p.sendMessage(text("Tu as déjà pris ta récompense aujourd'hui. Reviens demain pour continuer ta série !", GRAY));
            return;
        }
        String yesterday = LocalDate.now(PARIS).minusDays(1).toString();
        int day = yesterday.equals(lastDay.get(id)) ? streak.getOrDefault(id, 0) + 1 : 1;
        long amount = daily.isEmpty() ? 10 : daily.get(Math.min(day, daily.size()) - 1);
        lastDay.put(id, LocalDate.now(PARIS).toString());
        streak.put(id, day);
        save();
        gems.change(p, amount, "recompense du jour " + day);
        p.sendMessage(text("Récompense du jour ", GOLD).append(text("— jour " + day + " de ta série", WHITE))
                .append(text(day < daily.size() ? "  (demain : +" + daily.get(day) + ")" : "  (série au maximum !)", GRAY)));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && !claimedToday(p.getUniqueId())) {
                p.sendMessage(text("» Ta récompense du jour t'attend : ", GOLD).append(text("/recompense", WHITE)));
            }
        }, 60L);
    }

    // ---------- le magasin ----------
    private static final class Shop implements InventoryHolder {
        final Inventory inv;
        final Map<Integer, Consumer<Player>> actions = new HashMap<>();

        Shop(Component title) {
            inv = Bukkit.createInventory(this, 27, title);
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static ItemStack icon(Material m, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(m);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private void open(Player p) {
        Shop shop = new Shop(text("Magasin Blockoxia", GOLD).decorate(TextDecoration.BOLD));
        UUID id = p.getUniqueId();
        int slot = 10;
        for (Map.Entry<String, Long> e : prices.entrySet()) {
            String cos = e.getKey();
            long price = e.getValue();
            boolean has = owned.getOrDefault(id, Set.of()).contains(cos);
            ItemStack item = cosmetics.preview(cos);
            ItemMeta meta = item.getItemMeta();
            meta.lore(has ? List.of(text("Déjà à toi", GREEN), text("Clic : le porter", GRAY))
                    : List.of(GemsModule.icon().append(text(" " + GemsModule.format(price), GOLD)).decoration(TextDecoration.ITALIC, false),
                    text(gems.balance(id) >= price ? "Clic : l'acheter" : "Il te manque " + GemsModule.format(price - gems.balance(id)), gems.balance(id) >= price ? GRAY : RED)));
            item.setItemMeta(meta);
            shop.inv.setItem(slot, item);
            shop.actions.put(slot, has ? pl -> {
                pl.closeInventory();
                cosmetics.wear(pl, cos);
            } : pl -> buy(pl, cos, price));
            slot += 2;
        }
        shop.inv.setItem(22, icon(Material.CLOCK, text("Récompense du jour", GOLD),
                List.of(text(claimedToday(id) ? "Déjà prise : reviens demain" : "Clic : la prendre", claimedToday(id) ? GRAY : GREEN),
                        text("Série en cours : " + streak.getOrDefault(id, 0) + " jour(s)", GRAY))));
        shop.actions.put(22, pl -> {
            claim(pl);
            open(pl);
        });
        shop.inv.setItem(18, icon(Material.PAPER, text("Ton solde", WHITE), List.of(gems.amount(id).decoration(TextDecoration.ITALIC, false))));
        shop.inv.setItem(26, icon(Material.BARRIER, text("Retirer mon cosmétique", WHITE), List.of(text("Clic : l'enlever de ta tête", GRAY))));
        shop.actions.put(26, pl -> {
            pl.closeInventory();
            cosmetics.remove(pl);
        });
        ItemStack pane = icon(Material.BLACK_STAINED_GLASS_PANE, Component.text(" "), List.of());
        for (int i = 0; i < 27; i++) {
            if (shop.inv.getItem(i) == null) {
                shop.inv.setItem(i, pane);
            }
        }
        p.openInventory(shop.inv);
    }

    private void buy(Player p, String cos, long price) {
        if (!gems.change(p, -price, "magasin : " + cos)) {
            p.sendMessage(text("Pas assez : il te manque " + GemsModule.format(price - gems.balance(p.getUniqueId())) + ".", RED));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return;
        }
        owned.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>()).add(cos);
        save();
        p.closeInventory();
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
        p.sendMessage(text("Acheté ! ", GREEN).append(text("Il est à toi pour toujours.", WHITE)));
        cosmetics.wear(p, cos);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Shop shop)) {
            return;
        }
        e.setCancelled(true);
        if (e.getWhoClicked() instanceof Player p && e.getClickedInventory() == shop.inv) {
            Consumer<Player> action = shop.actions.get(e.getSlot());
            if (action != null) {
                action.accept(p);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Shop) {
            e.setCancelled(true);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Seul un joueur peut faire ça.");
            return true;
        }
        if (command.getName().equals("recompense")) {
            claim(p);
        } else {
            open(p);
        }
        return true;
    }
}
