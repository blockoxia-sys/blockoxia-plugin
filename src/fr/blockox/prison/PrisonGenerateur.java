package fr.blockox.prison;

import java.util.List;
import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

/**
 * Le monde de la Prison : une mer sans fin, et rien d'autre. Le decor (canyon, mines, citadelle) est colle par-dessus
 * avec FAWE. Pourquoi une mer : le decor est entoure d'eau ; avec un monde normal, des collines poussaient autour.
 * Multiverse : mv create prison normal -g Blockoxia:prison
 */
public final class PrisonGenerateur extends ChunkGenerator {
    /** Le dessus de l'eau (le decor est construit pour une mer a cette hauteur : ne pas changer seul). */
    public static final int MER = 40;
    /** Le fond de la mer (sable). */
    static final int FOND = 19;

    @Override
    public void generateNoise(WorldInfo info, Random random, int chunkX, int chunkZ, ChunkData data) {
        int min = data.getMinHeight();
        data.setRegion(0, min, 0, 16, min + 1, 16, Material.BEDROCK);
        data.setRegion(0, min + 1, 0, 16, FOND - 3, 16, Material.STONE);
        data.setRegion(0, FOND - 3, 0, 16, FOND + 1, 16, Material.SAND);
        data.setRegion(0, FOND + 1, 0, 16, MER + 1, 16, Material.WATER);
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
        return new Location(world, 0.5, MER + 1, 0.5);
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo info) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(WorldInfo worldInfo, int x, int y, int z) {
                return Biome.OCEAN;
            }

            @Override
            public List<Biome> getBiomes(WorldInfo worldInfo) {
                return List.of(Biome.OCEAN);
            }
        };
    }
}
