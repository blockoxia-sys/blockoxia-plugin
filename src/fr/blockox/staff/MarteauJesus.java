package fr.blockox.staff;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** LE MARTEAU DE JESUS (Meox, 03/12 : "donne-moi un marteau de Jesus avec plein d'abilities abusees, sur le marteau en
 * rubis") : le jouet des devs, sur le modele du marteau en emeraude rouge (blockoxia:rubis_marteau). /rubis jesus.
 * Il ne casse AUCUN bloc (la foudre est un effet, pas du feu) : on peut s'amuser dans le hub sans abimer le decor.
 * Seul un dev (blockoxia.dev.deco) declenche ses pouvoirs : un joueur qui le recupererait n'aurait qu'un marteau.
 * Les PNJ (mannequins) et les decors ne sont jamais pousses : seuls les joueurs et les monstres.
 * - clic droit : la FOUDRE DIVINE la ou l'on vise, et une onde de choc ;
 * - accroupi + clic droit : le JUGEMENT DERNIER, une couronne d'eclairs autour de soi, tout le monde s'envole ;
 * - clic gauche dans le vide : l'ASCENSION, on part dans le ciel et on redescend en planant ;
 * - accroupi + clic gauche : la MULTIPLICATION DES PAINS (une pluie de pains, qu'on ne ramasse pas) ;
 * - frapper : la cible s'envole sous un eclair ;
 * - en main : on MARCHE SUR L'EAU, un halo de lumiere, vitesse, saut et regeneration. */
public final class MarteauJesus implements Listener {
    private static final String PERMISSION = "blockoxia.dev.deco";
    private static final TextColor GOLD = TextColor.color(0xFFD640), RED = TextColor.color(0xFF4A5A);
    private final JavaPlugin plugin;
    private final NamespacedKey key;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private long tick;

    public MarteauJesus(JavaPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "marteau_jesus");
    }

    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::aura, 20L, 4L);
    }

    public void give(Player p) {
        ItemStack it = new ItemStack(Material.MACE);
        ItemMeta m = it.getItemMeta();
        m.setItemModel(NamespacedKey.fromString("blockoxia:rubis_marteau"));
        m.itemName(Component.text("Marteau de Jésus", GOLD).decorate(TextDecoration.BOLD));
        m.lore(List.of(
                line("Clic droit", "la foudre divine"),
                line("Accroupi + clic droit", "le Jugement dernier"),
                line("Clic gauche", "l'Ascension"),
                line("Accroupi + clic gauche", "la multiplication des pains"),
                line("Frapper", "ta cible s'envole"),
                line("En main", "tu marches sur l'eau")));
        m.setEnchantmentGlintOverride(true);
        m.setUnbreakable(true);
        m.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        p.getInventory().addItem(it);
        p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.8f, 1.2f);
        p.sendMessage(Component.text("✝ Le Marteau de Jésus est à toi. Fais-en bon usage...", GOLD));
    }

    private static Component line(String how, String what) {
        return Component.text(how + " : ", NamedTextColor.GRAY).append(Component.text(what, RED))
                .decoration(TextDecoration.ITALIC, false);
    }

    private boolean holds(Player p) {
        ItemStack it = p.getInventory().getItemInMainHand();
        return it.getType() == Material.MACE && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE)
                && p.hasPermission(PERMISSION);
    }

    /** Un pouvoir n'est pas relance avant "ms" millisecondes (sinon un clic en declenche 2). */
    private boolean ready(Player p, String power, long ms) {
        long now = System.currentTimeMillis();
        String k = p.getUniqueId() + ":" + power;
        Long last = cooldowns.get(k);
        if (last != null && now - last < ms) {
            return false;
        }
        cooldowns.put(k, now);
        return true;
    }

    private static void bar(Player p, String text) {
        p.sendActionBar(Component.text("✝ " + text, GOLD));
    }

    /** Ce qu'un pouvoir a le droit de pousser : les joueurs (pas soi) et les monstres. Jamais les PNJ ni les decors. */
    private static boolean pushable(Entity e, Player self) {
        return !e.equals(self) && (e instanceof Player || e instanceof Mob);
    }

    private static void launch(Entity e, Location from, double out, double up) {
        Vector v = e.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (v.lengthSquared() < 0.01) {
            v = new Vector(0, 0, 0);
        } else {
            v.normalize().multiply(out);
        }
        e.setVelocity(v.setY(up));
    }

    // ---------- les clics ----------

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !holds(e.getPlayer())) {
            return;
        }
        Player p = e.getPlayer();
        Action a = e.getAction();
        boolean right = a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK;
        if (right) {
            e.setCancelled(true);
            if (p.isSneaking()) {
                judgement(p);
            } else {
                divineLightning(p);
            }
        } else if (a == Action.LEFT_CLICK_AIR) {
            if (p.isSneaking()) {
                breadRain(p);
            } else {
                ascension(p);
            }
        }
    }

    private void divineLightning(Player p) {
        if (!ready(p, "foudre", 600)) {
            return;
        }
        Block b = p.getTargetBlockExact(80);
        Location at = b != null ? b.getLocation().add(0.5, 1, 0.5)
                : p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(40));
        World w = at.getWorld();
        w.strikeLightningEffect(at);
        w.spawnParticle(Particle.END_ROD, at, 80, 1.5, 1.5, 1.5, 0.15);
        w.spawnParticle(Particle.ELECTRIC_SPARK, at, 120, 2, 1, 2, 0.4);
        w.playSound(at, Sound.ITEM_TRIDENT_THUNDER, 1.4f, 1.0f);
        for (Entity e : w.getNearbyEntities(at, 6, 6, 6)) {
            if (pushable(e, p)) {
                launch(e, at, 1.6, 0.9);
            }
        }
        bar(p, "Foudre divine !");
    }

    private void judgement(Player p) {
        if (!ready(p, "jugement", 3000)) {
            return;
        }
        Location c = p.getLocation();
        World w = c.getWorld();
        for (int i = 0; i < 8; i++) {
            double ang = Math.PI * 2 * i / 8;
            Location at = c.clone().add(Math.cos(ang) * 7, 0, Math.sin(ang) * 7);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                w.strikeLightningEffect(at);
                w.spawnParticle(Particle.TOTEM_OF_UNDYING, at.clone().add(0, 1, 0), 40, 0.5, 1, 0.5, 0.4);
            }, i * 2L);
        }
        w.playSound(c, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2f, 0.7f);
        w.playSound(c, Sound.BLOCK_BEACON_POWER_SELECT, 1.5f, 0.6f);
        for (Entity e : w.getNearbyEntities(c, 10, 6, 10)) {
            if (pushable(e, p) && e instanceof LivingEntity le) {
                launch(e, c, 1.2, 1.4);
                le.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 50, 1, false, false, true));
            }
        }
        bar(p, "Le Jugement dernier !");
    }

    private void ascension(Player p) {
        if (!ready(p, "ascension", 1500)) {
            return;
        }
        p.setVelocity(p.getLocation().getDirection().multiply(0.6).setY(2.2));
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 160, 0, false, false, true));
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.7f, 1.6f);
        for (int i = 0; i < 12; i++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) {
                    p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation(), 12, 0.3, 0.2, 0.3, 0.02);
                    p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 6, 0.4, 0.1, 0.4, 0.01);
                }
            }, i * 2L);
        }
        bar(p, "Ascension !");
    }

    private void breadRain(Player p) {
        if (!ready(p, "pains", 2500)) {
            return;
        }
        Location c = p.getLocation().add(0, 4, 0);
        World w = c.getWorld();
        w.playSound(c, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.5f);
        for (int i = 0; i < 24; i++) {
            final int k = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                double ang = k * 0.9;
                Item bread = w.dropItem(c, new ItemStack(Material.BREAD));
                bread.setVelocity(new Vector(Math.cos(ang) * 0.35, 0.25, Math.sin(ang) * 0.35));
                bread.setCanPlayerPickup(false);
                bread.setCanMobPickup(false);
                w.spawnParticle(Particle.HAPPY_VILLAGER, bread.getLocation(), 3, 0.2, 0.2, 0.2, 0);
                Bukkit.getScheduler().runTaskLater(plugin, bread::remove, 100L);
            }, i);
        }
        bar(p, "Multiplication des pains !");
    }

    // ---------- frapper ----------

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !holds(p) || !pushable(e.getEntity(), p)) {
            return;
        }
        if (!ready(p, "frappe", 300)) {
            return;
        }
        Entity t = e.getEntity();
        Location at = t.getLocation();
        at.getWorld().strikeLightningEffect(at);
        at.getWorld().spawnParticle(Particle.FIREWORK, at.clone().add(0, 1, 0), 60, 0.4, 0.6, 0.4, 0.25);
        Bukkit.getScheduler().runTask(plugin, () -> launch(t, p.getLocation(), 1.4, 1.6));
        bar(p, "Châtiment !");
    }

    // ---------- en main : marcher sur l'eau, le halo ----------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (p.isSneaking() || !holds(p)) {
            return;
        }
        Block feet = e.getTo().getBlock();
        Block below = e.getTo().clone().add(0, -0.2, 0).getBlock();
        if (feet.getType() == Material.WATER || below.getType() == Material.WATER && feet.getType().isAir()) {
            Vector v = p.getVelocity();
            if (feet.getType() == Material.WATER) {
                p.setVelocity(new Vector(v.getX(), 0.32, v.getZ()));
            } else if (v.getY() < 0) {
                p.setVelocity(new Vector(v.getX(), 0, v.getZ()));
                p.setFallDistance(0);
            }
            if ((tick & 1) == 0) {
                p.getWorld().spawnParticle(Particle.SPLASH, e.getTo(), 6, 0.3, 0, 0.3, 0);
            }
        }
    }

    private void aura() {
        tick++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!holds(p)) {
                continue;
            }
            Location head = p.getLocation().add(0, 2.25, 0);
            for (int i = 0; i < 8; i++) {
                double ang = Math.PI * 2 * i / 8 + tick * 0.25;
                p.getWorld().spawnParticle(Particle.END_ROD, head.clone().add(Math.cos(ang) * 0.45, 0, Math.sin(ang) * 0.45),
                        1, 0, 0, 0, 0);
            }
            if (tick % 5 == 0) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 1, false, false, false));
                p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 40, 1, false, false, false));
                p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 1, false, false, false));
            }
        }
    }
}
