package io.github.brainage04.dimensionstructurevariants;

import com.google.common.collect.Lists;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * An End city that may stand in the sea, ported from FloodedEnd's {@code EndCityAtSea}. Vanilla
 * asks the world surface heightmap where the ground is ({@code EndCityStructure.java:34-35}), which
 * over an ocean is the water, so a city there stands on the sea surface. Where the lowest corner of
 * the placement box has water over it, this city stands on the ocean floor and its ship floats at
 * the water surface ({@link EndShipMooring}). Where no corner has water, it is vanilla's city.
 */
public final class EndCityAtSea extends Structure {
    public static final String NAME = "end_city_at_sea";
    public static final MapCodec<EndCityAtSea> CODEC = simpleCodec(EndCityAtSea::new);
    public static final StructureType<EndCityAtSea> TYPE = () -> CODEC;

    /**
     * Vanilla's placement gate: an End city only generates where the ground reaches this y ({@code
     * EndCityStructure.java:34-35}). A city with water over its floor is judged by {@link
     * #isMostlyUnderWater} instead, because Overworld ocean floors lie far below it.
     */
    private static final int MINIMUM_GROUND_Y = 60;

    /** The start's x and z inside its chunk (vanilla's {@code START_OFFSET_IN_CHUNK}). */
    private static final int START_OFFSET_IN_CHUNK = 7;

    /** Vanilla's five-by-five placement box: how far its corners lie from the start per axis. */
    private static final int BOX_OFFSET = 5;

    public EndCityAtSea(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getBlockX(START_OFFSET_IN_CHUNK);
        int z = context.chunkPos().getBlockZ(START_OFFSET_IN_CHUNK);
        if (!context.couldValidBiomeExistInTerrainColumn(x, z)) return Optional.empty();

        Rotation rotation = Rotation.getRandom(context.random());
        int surfaceY = lowestGroundY(context, rotation, Heightmap.Types.WORLD_SURFACE_WG);
        int floorY = lowestGroundY(context, rotation, Heightmap.Types.OCEAN_FLOOR_WG);
        boolean wet = floorY < surfaceY;
        if (!wet && surfaceY < MINIMUM_GROUND_Y) return Optional.empty();

        BlockPos origin = new BlockPos(x, wet ? floorY : surfaceY, z);
        List<StructurePiece> pieces = Lists.newArrayList();
        EndCityPieces.startHouseTower(
                context.structureTemplateManager(), origin, rotation, pieces, context.random());
        if (wet) {
            int waterSurfaceY =
                    EndShipMooring.waterSurfaceY(context.chunkGenerator().getSeaLevel());
            if (isMostlyUnderWater(pieces, context, floorY, waterSurfaceY)) return Optional.empty();
            EndShipMooring.moor(context, pieces, waterSurfaceY);
        }
        return Optional.of(
                new GenerationStub(origin, builder -> pieces.forEach(builder::addPiece)));
    }

    /**
     * Whether the city's buildings have more of their height under the water than above it: the
     * water above the floor is deeper than the tallest building rises over the surface. Such a city
     * would be a seabed ruin whose towers hardly show, so it is not generated. The ship is left
     * out, because it is moved to the surface.
     */
    private static boolean isMostlyUnderWater(
            List<StructurePiece> pieces, GenerationContext context, int floorY, int waterSurfaceY) {
        StructureTemplate ship =
                context.structureTemplateManager().getOrCreate(EndShipMooring.SHIP_TEMPLATE);
        int top = floorY;
        for (StructurePiece piece : pieces) {
            if (EndShipMooring.isShip(piece, ship)) continue;
            top = Math.max(top, piece.getBoundingBox().maxY());
        }
        return top - waterSurfaceY < waterSurfaceY - floorY;
    }

    /**
     * The lowest of the four corners of the start's placement box, offset as {@code
     * Structure.getLowestYIn5by5Box} offsets them for {@code rotation}, read from {@code
     * heightmap}.
     */
    private static int lowestGroundY(
            GenerationContext context, Rotation rotation, Heightmap.Types heightmap) {
        int dx = BOX_OFFSET;
        int dz = BOX_OFFSET;
        if (rotation == Rotation.CLOCKWISE_90) {
            dx = -BOX_OFFSET;
        } else if (rotation == Rotation.CLOCKWISE_180) {
            dx = -BOX_OFFSET;
            dz = -BOX_OFFSET;
        } else if (rotation == Rotation.COUNTERCLOCKWISE_90) {
            dz = -BOX_OFFSET;
        }
        int x = context.chunkPos().getBlockX(START_OFFSET_IN_CHUNK);
        int z = context.chunkPos().getBlockZ(START_OFFSET_IN_CHUNK);
        return Math.min(
                Math.min(height(context, heightmap, x, z), height(context, heightmap, x, z + dz)),
                Math.min(
                        height(context, heightmap, x + dx, z),
                        height(context, heightmap, x + dx, z + dz)));
    }

    private static int height(GenerationContext context, Heightmap.Types heightmap, int x, int z) {
        return context.chunkGenerator()
                .getFirstOccupiedHeight(
                        x, z, heightmap, context.heightAccessor(), context.randomState());
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
