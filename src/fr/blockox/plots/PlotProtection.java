package fr.blockox.plots;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.world.StructureGrowEvent;

/** Dans le monde des parcelles : on ne touche qu'a SA parcelle (ou celle d'un ami), et rien ne deborde d'une parcelle a
 * l'autre ni sur les chemins (eau, lave, pistons, explosions, feu, arbres qui poussent). */
final class PlotProtection implements Listener {
    private final PlotsModule plots;
    private final Map<UUID, Long> lastWarn = new HashMap<>();

    PlotProtection(PlotsModule plots) {
        this.plots = plots;
    }

    /** Vrai si le joueur n'a pas le droit : il recoit alors un petit message (au plus un par seconde). */
    private boolean deny(Player p, Location loc) {
        if (plots.canBuild(p, loc)) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - lastWarn.getOrDefault(p.getUniqueId(), 0L) > 1000) {
            lastWarn.put(p.getUniqueId(), now);
            String why;
            if (loc.getBlockY() <= loc.getWorld().getMinHeight()) {
                why = "La bedrock ne se casse pas : dessous, c'est le vide.";
            } else if (Grid.isRoad(loc.getBlockX(), loc.getBlockZ())) {
                why = "Les chemins, les bordures et les panneaux sont à tout le monde : on n'y touche pas.";
            } else {
                why = "Ce n'est pas ta parcelle : tu ne peux rien toucher ici.";
            }
            p.sendActionBar(Txt.c(why, Txt.RED));
        }
        return true;
    }

    private boolean plotWorld(Location loc) {
        return plots.isPlotWorld(loc.getWorld());
    }

    private boolean samePlot(Location a, Location b) {
        PlotId ia = Grid.idAt(a);
        return ia != null && ia.equals(Grid.idAt(b));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        Block block = e.getClickedBlock();
        if (block != null && deny(e.getPlayer(), block.getLocation())) {
            e.setUseInteractedBlock(Event.Result.DENY);
            e.setUseItemInHand(Event.Result.DENY);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (deny(e.getPlayer(), e.getRightClicked().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (deny(e.getPlayer(), e.getRightClicked().getLocation())) {
            e.setCancelled(true);
        }
    }

    private static Player attacker(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!plotWorld(e.getEntity().getLocation())) {
            return;
        }
        Player p = attacker(e.getDamager());
        if (e.getEntity() instanceof Player) {
            e.setCancelled(true); // pas de combat dans le Creatif
        } else if (p != null && deny(p, e.getEntity().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onVehicle(VehicleDestroyEvent e) {
        Player p = attacker(e.getAttacker());
        if (p != null && deny(p, e.getVehicle().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        if (!plotWorld(e.getEntity().getLocation())) {
            return;
        }
        Player p = attacker(e.getRemover());
        if (p == null || deny(p, e.getEntity().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        if (e.getPlayer() != null && deny(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    // ---------- ce qui bouge tout seul : jamais d'une parcelle a l'autre ----------
    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (plotWorld(e.getLocation())) {
            e.blockList().removeIf(b -> !samePlot(e.getLocation(), b.getLocation()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        Location origin = e.getBlock().getLocation();
        if (plotWorld(origin)) {
            e.blockList().removeIf(b -> !samePlot(origin, b.getLocation()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (plotWorld(e.getBlock().getLocation()) && !samePlot(e.getBlock().getLocation(), e.getToBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        Location origin = e.getBlock().getLocation();
        if (!plotWorld(origin)) {
            return;
        }
        BlockFace dir = e.getDirection();
        boolean out = !samePlot(origin, e.getBlock().getRelative(dir).getLocation());
        for (Block b : e.getBlocks()) {
            out |= !samePlot(origin, b.getLocation()) || !samePlot(origin, b.getRelative(dir).getLocation());
        }
        if (out) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        Location origin = e.getBlock().getLocation();
        if (!plotWorld(origin)) {
            return;
        }
        for (Block b : e.getBlocks()) {
            if (!samePlot(origin, b.getLocation()) || !samePlot(origin, b.getRelative(e.getDirection()).getLocation())) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (plotWorld(e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (plotWorld(e.getBlock().getLocation()) && e.getCause() != BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL
                && e.getCause() != BlockIgniteEvent.IgniteCause.FIREBALL) {
            e.setCancelled(true); // le feu ne se propage pas tout seul
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        if (plotWorld(e.getBlock().getLocation()) && !samePlot(e.getSource().getLocation(), e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGrow(StructureGrowEvent e) {
        if (plotWorld(e.getLocation())) {
            e.getBlocks().removeIf(state -> !samePlot(e.getLocation(), state.getLocation()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        if (plotWorld(e.getBlock().getLocation()) && !(e.getEntity() instanceof Player) && Grid.idAt(e.getBlock().getLocation()) == null) {
            e.setCancelled(true); // un bloc qui tombe ne se pose pas sur le chemin
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onDispense(BlockDispenseEvent e) {
        Block block = e.getBlock();
        if (plotWorld(block.getLocation()) && block.getBlockData() instanceof Directional dir
                && !Objects.equals(Grid.idAt(block.getLocation()), Grid.idAt(block.getRelative(dir.getFacing()).getLocation()))) {
            e.setCancelled(true);
        }
    }
}
