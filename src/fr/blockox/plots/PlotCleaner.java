package fr.blockox.plots;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

/** Remet une parcelle comme le generateur l'a faite (bedrock, pierre, terre, herbe, air), deux chunks par tick.
 * On lit une copie du chunk et on ne change QUE les blocs differents : une parcelle presque vide se vide en un instant. */
final class PlotCleaner extends BukkitRunnable {
    private static final int CHUNKS_PER_TICK = 2;
    private final World world;
    private final int x0, z0, x1, z1, minY, maxY;
    private final Runnable done;
    private final List<int[]> chunks = new ArrayList<>();
    private int next;

    PlotCleaner(World world, PlotId id, Runnable done) {
        this.world = world;
        this.done = done;
        x0 = Grid.minX(id);
        z0 = Grid.minZ(id);
        x1 = x0 + Grid.PLOT - 1;
        z1 = z0 + Grid.PLOT - 1;
        minY = world.getMinHeight();
        maxY = world.getMaxHeight();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                chunks.add(new int[] {cx, cz});
            }
        }
    }

    private Material expected(int y) {
        if (y == minY) {
            return Material.BEDROCK;
        }
        if (y < Grid.FLOOR - 3) {
            return Material.STONE;
        }
        if (y < Grid.FLOOR) {
            return Material.DIRT;
        }
        return y == Grid.FLOOR ? Material.GRASS_BLOCK : Material.AIR;
    }

    @Override
    public void run() {
        for (int n = 0; n < CHUNKS_PER_TICK && next < chunks.size(); n++, next++) {
            int[] c = chunks.get(next);
            Chunk chunk = world.getChunkAt(c[0], c[1]);
            ChunkSnapshot snap = chunk.getChunkSnapshot(false, false, false);
            int ax = Math.max(x0, c[0] << 4), bx = Math.min(x1, (c[0] << 4) + 15);
            int az = Math.max(z0, c[1] << 4), bz = Math.min(z1, (c[1] << 4) + 15);
            for (int x = ax; x <= bx; x++) {
                for (int z = az; z <= bz; z++) {
                    for (int y = minY; y < maxY; y++) {
                        Material want = expected(y);
                        if (snap.getBlockType(x & 15, y, z & 15) != want) {
                            chunk.getBlock(x & 15, y, z & 15).setType(want, false);
                        }
                    }
                }
            }
            for (Entity e : chunk.getEntities()) {
                Location l = e.getLocation();
                if (!(e instanceof Player) && l.getBlockX() >= x0 && l.getBlockX() <= x1 && l.getBlockZ() >= z0 && l.getBlockZ() <= z1) {
                    e.remove();
                }
            }
        }
        if (next >= chunks.size()) {
            cancel();
            done.run();
        }
    }
}
