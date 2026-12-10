package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.mixin.ITemplateStructurePieceAccess;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

public final class EndShipMooring {
    static final Identifier SHIP_TEMPLATE = Identifier.withDefaultNamespace("end_city/ship");

    /** How far under the topmost water block the ship's lowest layer lies (FloodedEnd's value). */
    static final int SHIP_DRAFT = 3;

    /** Blocks of water between the seabed and the ship's keel. */
    private static final int MOORING_CLEARANCE = 2;

    private EndShipMooring() {}

    /**
     * Whether {@code piece} is built from the ship template. The template's id identifies it: a
     * piece a start kept holds the template object it was made with, which a resource reload
     * replaces ({@code StructureTemplateManager.java:116-118}).
     */
    public static boolean isShip(final StructurePiece piece) {
        return piece instanceof ITemplateStructurePieceAccess template
                && SHIP_TEMPLATE.equals(template.dimensionstructurevariants$templateLocation());
    }

    static OptionalInt moor(
            final Structure.GenerationContext context,
            final List<StructurePiece> pieces,
            final int waterSurfaceY) {
        int dy = 0;
        boolean hasShip = false;
        for (StructurePiece piece : pieces) {
            if (!isShip(piece)) {
                continue;
            }
            final int shipShift = waterSurfaceY - SHIP_DRAFT - piece.getBoundingBox().minY();
            if (hasShip && dy != shipShift) {
                return OptionalInt.empty();
            }
            dy = shipShift;
            hasShip = true;
        }
        if (!hasShip) {
            return OptionalInt.of(0);
        }

        final BoundingBox area = placeableArea(context);
        final Long2IntOpenHashMap seabed = new Long2IntOpenHashMap();
        seabed.defaultReturnValue(Integer.MIN_VALUE);
        for (StructurePiece piece : pieces) {
            final BoundingBox moved = piece.getBoundingBox().moved(0, dy, 0);
            if (!inside(area, moved) || moved.minY() < area.minY() || moved.maxY() > area.maxY()) {
                return OptionalInt.empty();
            }
            final boolean ship = isShip(piece);
            final int highestFloor = moved.minY() - (ship ? MOORING_CLEARANCE : 0);
            for (int x = moved.minX(); x <= moved.maxX(); x++) {
                for (int z = moved.minZ(); z <= moved.maxZ(); z++) {
                    if (seabed(context, seabed, x, z) > highestFloor) {
                        return OptionalInt.empty();
                    }
                    if (ship && !hasWaterSurface(context, x, z, waterSurfaceY)) {
                        return OptionalInt.empty();
                    }
                }
            }
        }
        for (StructurePiece piece : pieces) {
            piece.move(0, dy, 0);
        }
        return OptionalInt.of(dy);
    }

    /**
     * Where a moved ship may end up. A chunk only places the pieces of a structure start within
     * {@link ChunkStatus#MAX_STRUCTURE_DISTANCE} chunks of it ({@code ChunkPyramid.java:23-28}), so
     * a ship pushed further than that would be placed only as far as the radius reaches and stand
     * in the world half built.
     */
    private static BoundingBox placeableArea(final Structure.GenerationContext context) {
        final ChunkPos chunk = context.chunkPos();
        final int distance = SectionPos.sectionToBlockCoord(ChunkStatus.MAX_STRUCTURE_DISTANCE);
        return new BoundingBox(
                chunk.getMinBlockX() - distance,
                context.heightAccessor().getMinY(),
                chunk.getMinBlockZ() - distance,
                chunk.getMaxBlockX() + distance,
                context.heightAccessor().getMaxY(),
                chunk.getMaxBlockZ() + distance);
    }

    private static boolean inside(final BoundingBox area, final BoundingBox box) {
        return box.minX() >= area.minX()
                && box.maxX() <= area.maxX()
                && box.minZ() >= area.minZ()
                && box.maxZ() <= area.maxZ();
    }

    private static boolean hasWaterSurface(
            final Structure.GenerationContext context,
            final int x,
            final int z,
            final int waterSurfaceY) {
        final NoiseColumn column =
                context.chunkGenerator()
                        .getBaseColumn(x, z, context.heightAccessor(), context.randomState());
        return column.getBlock(waterSurfaceY).getFluidState().is(FluidTags.WATER)
                && column.getBlock(waterSurfaceY + 1).isAir();
    }

    private static int seabed(
            final Structure.GenerationContext context,
            final Long2IntOpenHashMap seabed,
            final int x,
            final int z) {
        final long key = BlockPos.asLong(x, 0, z);
        int height = seabed.get(key);
        if (height == Integer.MIN_VALUE) {
            height =
                    context.chunkGenerator()
                            .getFirstOccupiedHeight(
                                    x,
                                    z,
                                    Heightmap.Types.OCEAN_FLOOR_WG,
                                    context.heightAccessor(),
                                    context.randomState());
            seabed.put(key, height);
        }
        return height;
    }
}
