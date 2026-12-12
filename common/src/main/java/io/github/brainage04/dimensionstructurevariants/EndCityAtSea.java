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

public final class EndCityAtSea extends Structure {
    public static final String NAME = "end_city_at_sea";
    public static final MapCodec<EndCityAtSea> CODEC = simpleCodec(EndCityAtSea::new);
    public static final StructureType<EndCityAtSea> TYPE = () -> CODEC;

    // Vanilla End city floor gate and 5x5 box offset (EndCityStructure.java:17,34).
    private static final int MINIMUM_GROUND_Y = 60;

    private static final int START_OFFSET_IN_CHUNK = 7;

    private static final int BOX_OFFSET = 5;

    public EndCityAtSea(final StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(final GenerationContext context) {
        final int x = context.chunkPos().getBlockX(START_OFFSET_IN_CHUNK);
        final int z = context.chunkPos().getBlockZ(START_OFFSET_IN_CHUNK);
        if (!context.couldValidBiomeExistInTerrainColumn(x, z)) {
            return Optional.empty();
        }

        final Rotation rotation = Rotation.getRandom(context.random());
        final BlockPos surface = lowestCorner(context, rotation, Heightmap.Types.WORLD_SURFACE_WG);
        final BlockPos floor = lowestCorner(context, rotation, Heightmap.Types.OCEAN_FLOOR_WG);
        final OptionalInt waterSurfaceY =
                floor.getY() < surface.getY()
                        ? waterSurfaceOver(context, floor)
                        : OptionalInt.empty();
        final boolean wet = waterSurfaceY.isPresent();
        if (!wet && surface.getY() < MINIMUM_GROUND_Y) {
            return Optional.empty();
        }

        BlockPos origin = new BlockPos(x, wet ? floor.getY() : surface.getY(), z);
        final List<StructurePiece> pieces = Lists.newArrayList();
        EndCityPieces.startHouseTower(
                context.structureTemplateManager(), origin, rotation, pieces, context.random());
        if (wet) {
            final OptionalInt shift =
                    EndShipMooring.moor(context, pieces, waterSurfaceY.getAsInt());
            if (shift.isEmpty()) {
                return Optional.empty();
            }
            origin = origin.offset(0, shift.getAsInt(), 0);
        }
        return Optional.of(
                new GenerationStub(origin, builder -> pieces.forEach(builder::addPiece)));
    }

    private static OptionalInt waterSurfaceOver(
            final GenerationContext context, final BlockPos corner) {
        final NoiseColumn column =
                context.chunkGenerator()
                        .getBaseColumn(
                                corner.getX(),
                                corner.getZ(),
                                context.heightAccessor(),
                                context.randomState());
        for (int y = context.heightAccessor().getMaxY();
                y >= context.heightAccessor().getMinY();
                y--) {
            final BlockState state = column.getBlock(y);
            if (state.isAir()) {
                continue;
            }
            return state.getFluidState().is(FluidTags.WATER)
                    ? OptionalInt.of(y)
                    : OptionalInt.empty();
        }
        return OptionalInt.empty();
    }

    private static BlockPos lowestCorner(
            final GenerationContext context,
            final Rotation rotation,
            final Heightmap.Types heightmap) {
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
        final int x = context.chunkPos().getBlockX(START_OFFSET_IN_CHUNK);
        final int z = context.chunkPos().getBlockZ(START_OFFSET_IN_CHUNK);
        BlockPos lowest = corner(context, heightmap, x, z);
        for (BlockPos candidate :
                List.of(
                        corner(context, heightmap, x, z + dz),
                        corner(context, heightmap, x + dx, z),
                        corner(context, heightmap, x + dx, z + dz))) {
            if (candidate.getY() < lowest.getY()) {
                lowest = candidate;
            }
        }
        return lowest;
    }

    private static BlockPos corner(
            final GenerationContext context,
            final Heightmap.Types heightmap,
            final int x,
            final int z) {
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
