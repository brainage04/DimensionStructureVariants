package io.github.brainage04.dimensionstructurevariants;

import com.google.common.collect.Lists;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;

/**
 * An End city that may stand in the sea, ported from FloodedEnd's {@code EndCityAtSea}. Vanilla
 * asks the world surface heightmap where the ground is ({@code EndCityStructure.java:34-35}), which
 * over an ocean is the water, so a city there stands on the sea surface. Where the generator's own
 * column over the lowest corner of the placement box ends in water, this city stands on the ocean
 * floor and its ship floats at the water surface ({@link EndShipMooring}); the city is refused when
 * its ship cannot be moored or by the {@link EndCityDepthRule}. Everywhere else it is vanilla's
 * city.
 */
public final class EndCityAtSea extends Structure {
    public static final String NAME = "end_city_at_sea";
    public static final MapCodec<EndCityAtSea> CODEC = simpleCodec(EndCityAtSea::new);
    public static final StructureType<EndCityAtSea> TYPE = () -> CODEC;

    /**
     * Vanilla's placement gate: an End city only generates where the ground reaches this y ({@code
     * EndCityStructure.java:34-35}). A city with water over its floor is judged by the {@link
     * EndCityDepthRule} instead, because Overworld ocean floors lie far below it.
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
        BlockPos surface = lowestCorner(context, rotation, Heightmap.Types.WORLD_SURFACE_WG);
        BlockPos floor = lowestCorner(context, rotation, Heightmap.Types.OCEAN_FLOOR_WG);
        OptionalInt waterSurfaceY =
                floor.getY() < surface.getY()
                        ? waterSurfaceOver(context, floor)
                        : OptionalInt.empty();
        boolean wet = waterSurfaceY.isPresent();
        if (!wet && surface.getY() < MINIMUM_GROUND_Y) return Optional.empty();

        BlockPos origin = new BlockPos(x, wet ? floor.getY() : surface.getY(), z);
        List<StructurePiece> pieces = Lists.newArrayList();
        EndCityPieces.startHouseTower(
                context.structureTemplateManager(), origin, rotation, pieces, context.random());
        if (wet
                && (EndCityDepthRule.refuses(
                                pieces, context, floor.getY(), waterSurfaceY.getAsInt())
                        || !EndShipMooring.moor(context, pieces, waterSurfaceY.getAsInt()))) {
            return Optional.empty();
        }
        return Optional.of(
                new GenerationStub(origin, builder -> pieces.forEach(builder::addPiece)));
    }

    /**
     * The y of the topmost block over {@code corner}, when the generator's own column there ends in
     * water. A heightmap difference shows only that something that is not air lies over the floor:
     * a generator whose default fluid is lava, or any other block, has no sea.
     */
    private static OptionalInt waterSurfaceOver(GenerationContext context, BlockPos corner) {
        NoiseColumn column =
                context.chunkGenerator()
                        .getBaseColumn(
                                corner.getX(),
                                corner.getZ(),
                                context.heightAccessor(),
                                context.randomState());
        for (int y = context.heightAccessor().getMaxY();
                y >= context.heightAccessor().getMinY();
                y--) {
            BlockState state = column.getBlock(y);
            if (state.isAir()) continue;
            return state.getFluidState().is(FluidTags.WATER)
                    ? OptionalInt.of(y)
                    : OptionalInt.empty();
        }
        return OptionalInt.empty();
    }

    /**
     * The lowest of the four corners of the start's placement box, offset as {@code
     * Structure.getLowestYIn5by5Box} offsets them for {@code rotation}, with its height read from
     * {@code heightmap} as the y.
     */
    private static BlockPos lowestCorner(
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
        BlockPos lowest = corner(context, heightmap, x, z);
        for (BlockPos candidate :
                List.of(
                        corner(context, heightmap, x, z + dz),
                        corner(context, heightmap, x + dx, z),
                        corner(context, heightmap, x + dx, z + dz))) {
            if (candidate.getY() < lowest.getY()) lowest = candidate;
        }
        return lowest;
    }

    private static BlockPos corner(
            GenerationContext context, Heightmap.Types heightmap, int x, int z) {
        return new BlockPos(
                x,
                context.chunkGenerator()
                        .getFirstOccupiedHeight(
                                x, z, heightmap, context.heightAccessor(), context.randomState()),
                z);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
