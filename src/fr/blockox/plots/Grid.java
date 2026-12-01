package fr.blockox.plots;

import org.bukkit.Location;
import org.bukkit.World;

/** La grille du monde des parcelles : une case = un chemin de 7 blocs puis une parcelle de 128 x 128. */
final class Grid {
    static final int PLOT = 128;
    static final int ROAD = 7;
    static final int CELL = PLOT + ROAD;
    static final int FLOOR = 64; // l'herbe est a y=64, on marche a 65

    private Grid() {
    }

    static int local(int v) {
        return Math.floorMod(v, CELL);
    }

    static boolean isRoad(int x, int z) {
        return local(x) < ROAD || local(z) < ROAD;
    }

    /** La parcelle sous (x, z), ou null sur un chemin. */
    static PlotId idAt(int x, int z) {
        if (isRoad(x, z)) {
            return null;
        }
        return new PlotId(Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
    }

    static PlotId idAt(Location loc) {
        return idAt(loc.getBlockX(), loc.getBlockZ());
    }

    /** Premier bloc (x) de la parcelle ; elle va de minX a minX + PLOT - 1. */
    static int minX(PlotId id) {
        return id.x() * CELL + ROAD;
    }

    static int minZ(PlotId id) {
        return id.z() * CELL + ROAD;
    }

    /** L'entree : sur le chemin, au milieu du bord nord, face a la parcelle. */
    static Location entrance(World world, PlotId id) {
        return new Location(world, minX(id) + PLOT / 2 + 0.5, FLOOR + 1, minZ(id) - 3.5, 0f, 0f);
    }
}
