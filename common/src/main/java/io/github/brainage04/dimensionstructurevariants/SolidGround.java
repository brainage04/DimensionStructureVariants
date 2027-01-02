package io.github.brainage04.dimensionstructurevariants;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;

public final class SolidGround {
    public static final TagKey<Structure> REQUIRED_BY =
            TagKey.create(
                    Registries.STRUCTURE, DimensionStructureVariants.of("requires_solid_ground"));

    public static final TagKey<Structure> REQUIRES_ISLAND_UNDER_FOOTPRINT =
            TagKey.create(
                    Registries.STRUCTURE,
                    DimensionStructureVariants.of("requires_island_under_footprint"));

    private static final int FOOTPRINT_RADIUS = 32;

    private static final int SAMPLE_STEP = 16;

    private static final int PIECE_SAMPLE_STEP = 8;

    static final double MAX_OVERHANG_WITHOUT_ADAPTATION = 0.4D;

    private SolidGround() {}

    public static boolean isRequiredBy(
            final Structure structure, final Structure.GenerationContext context) {
        return context.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE)
                .get(REQUIRED_BY)
                .map(tag -> tag.stream().anyMatch(holder -> holder.value() == structure))
                .orElse(false);
    }

    public static boolean isPresent(final Structure.GenerationContext context) {
        final ChunkGenerator generator = context.chunkGenerator();
        final LevelHeightAccessor heightAccessor = context.heightAccessor();
        final RandomState randomState = context.randomState();
        final ChunkPos chunk = context.chunkPos();
        final int startX = chunk.getMinBlockX();
        final int startZ = chunk.getMinBlockZ();
        for (int dx = -FOOTPRINT_RADIUS; dx <= FOOTPRINT_RADIUS; dx += SAMPLE_STEP) {
            for (int dz = -FOOTPRINT_RADIUS; dz <= FOOTPRINT_RADIUS; dz += SAMPLE_STEP) {
                if (isVoid(startX + dx, startZ + dz, generator, heightAccessor, randomState)) {
                    return false;
                }
            }
        }
        return true;
    }

    public static boolean isLevelUnder(
            final StructureStart start,
            final ChunkGenerator generator,
            final LevelHeightAccessor heightAccessor,
            final RandomState randomState) {
        final boolean adapted = start.getStructure().terrainAdaptation() != TerrainAdjustment.NONE;
        final int reach = adapted ? Beardifier.BEARD_KERNEL_RADIUS : 0;
        int sampled = 0;
        int overVoid = 0;
        for (StructurePiece piece : start.getPieces()) {
            final BoundingBox box = piece.getBoundingBox().inflatedBy(reach, 0, reach);
            for (int x = box.minX(); x <= box.maxX(); x += PIECE_SAMPLE_STEP) {
                for (int z = box.minZ(); z <= box.maxZ(); z += PIECE_SAMPLE_STEP) {
                    sampled++;
                    if (isVoid(x, z, generator, heightAccessor, randomState)) {
                        if (adapted) {
                            return false;
                        }
                        overVoid++;
                    }
                }
            }
        }
        return overVoid <= sampled * MAX_OVERHANG_WITHOUT_ADAPTATION;
    }

    private static boolean isVoid(
            final int x,
            final int z,
            final ChunkGenerator generator,
            final LevelHeightAccessor heightAccessor,
            final RandomState randomState) {
        return generator.getFirstOccupiedHeight(
                        x, z, Heightmap.Types.WORLD_SURFACE_WG, heightAccessor, randomState)
                <= heightAccessor.getMinY();
    }
}
