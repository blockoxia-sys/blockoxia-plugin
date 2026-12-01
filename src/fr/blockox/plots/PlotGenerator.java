package fr.blockox.plots;

import java.util.List;
import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

/** Genere le monde des parcelles : de l'herbe, des chemins en gres lisse, une bordure en dalles autour de chaque parcelle. */
public final class PlotGenerator extends ChunkGenerator {
    static final Material ROAD = Material.SMOOTH_SANDSTONE;
    static final Material ROAD_LINE = Material.CUT_SANDSTONE;
    static final Material WALL_FREE = Material.SMOOTH_STONE_SLAB;
    static final Material WALL_TAKEN = Material.QUARTZ_SLAB;

    @Override
    public void generateNoise(WorldInfo info, Random random, int chunkX, int chunkZ, ChunkData data) {
        int min = data.getMinHeight();
        int floor = Grid.FLOOR;
        data.setRegion(0, min, 0, 16, min + 1, 16, Material.BEDROCK);
        data.setRegion(0, min + 1, 0, 16, floor - 3, 16, Material.STONE);
        data.setRegion(0, floor - 3, 0, 16, floor, 16, Material.DIRT);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int lx = Grid.local(chunkX * 16 + x);
                int lz = Grid.local(chunkZ * 16 + z);
                boolean roadX = lx < Grid.ROAD;
                boolean roadZ = lz < Grid.ROAD;
                if (!roadX && !roadZ) {
                    data.setBlock(x, floor, z, Material.GRASS_BLOCK);
                    continue;
                }
                boolean line = (roadX && lx == Grid.ROAD / 2 && !roadZ) || (roadZ && lz == Grid.ROAD / 2 && !roadX);
                data.setBlock(x, floor, z, line ? ROAD_LINE : ROAD);
                // la bordure longe les parcelles, sans couper les croisements
                boolean wall = (roadX && !roadZ && (lx == 0 || lx == Grid.ROAD - 1))
                        || (roadZ && !roadX && (lz == 0 || lz == Grid.ROAD - 1));
                if (wall) {
                    data.setBlock(x, floor + 1, z, WALL_FREE);
                }
            }
        }
    }

    @Override
    public boolean shouldGenerateNoise() {
        return false;
    }

    @Override
    public boolean shouldGenerateSurface() {
        return false;
    }

    @Override
    public boolean shouldGenerateCaves() {
        return false;
    }

    @Override
    public boolean shouldGenerateDecorations() {
        return false;
    }

    @Override
    public boolean shouldGenerateMobs() {
        return false;
    }

    @Override
    public boolean shouldGenerateStructures() {
        return false;
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, Grid.ROAD / 2 + 0.5, Grid.FLOOR + 1, Grid.ROAD / 2 + 0.5);
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo info) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(WorldInfo worldInfo, int x, int y, int z) {
                return Biome.PLAINS;
            }

            @Override
            public List<Biome> getBiomes(WorldInfo worldInfo) {
                return List.of(Biome.PLAINS);
            }
        };
    }
}
