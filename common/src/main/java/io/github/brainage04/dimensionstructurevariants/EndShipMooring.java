package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.mixin.TemplateStructurePieceAccess;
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

    static final Identifier BRIDGE_END_TEMPLATE =
            Identifier.withDefaultNamespace("end_city/bridge_end");

    /** The least blocks of water over the ship's keel once the city is raised toward the sea. */
    static final int MIN_KEEL_DEPTH = 1;

    /** Blocks of water between the seabed and the ship's keel. */
    private static final int MOORING_CLEARANCE = 2;

    private EndShipMooring() {}

    /**
     * Whether {@code piece} is built from the ship template. The template's id identifies it: a
     * piece a start kept holds the template object it was made with, which a resource reload
     * replaces ({@code StructureTemplateManager.java:116-118}).
     */
    public static boolean isShip(StructurePiece piece) {
        return piece instanceof TemplateStructurePieceAccess template
                && SHIP_TEMPLATE.equals(template.dimensionstructurevariants$templateLocation());
    }

    public static boolean isBridgeEnd(StructurePiece piece) {
        return piece instanceof TemplateStructurePieceAccess template
                && BRIDGE_END_TEMPLATE.equals(
                        template.dimensionstructurevariants$templateLocation());
    }

    /**
     * The floor y of the bridge end that is the city's archway at the water: the highest one at or
     * under {@code waterSurfaceY}, else the lowest one above it. Empty when there is none.
     */
    public static OptionalInt archwayFloor(
            List<? extends StructurePiece> pieces, int waterSurfaceY) {
        Integer below = null;
        Integer above = null;
        for (StructurePiece piece : pieces) {
            if (!isBridgeEnd(piece)) continue;
            int floor = piece.getBoundingBox().minY();
            if (floor <= waterSurfaceY) {
                if (below == null || floor > below) below = floor;
            } else if (above == null || floor < above) {
                above = floor;
            }
        }
        if (below != null) return OptionalInt.of(below);
        return above == null ? OptionalInt.empty() : OptionalInt.of(above);
    }

    /**
     * How far the whole city moves in y, ship and gate arm rigidly: the ship's keel goes {@link
     * #SHIP_DRAFT} under the topmost water block, then the city is raised toward the sea until the
     * floor of its {@linkplain #archwayFloor archway} is level with the topmost water block, or the
     * keel is only {@link #MIN_KEEL_DEPTH} under it. Empty when the city has no ship.
     */
    public static OptionalInt shift(List<? extends StructurePiece> pieces, int waterSurfaceY) {
        Integer keel = null;
        for (StructurePiece piece : pieces) {
            if (isShip(piece)) keel = piece.getBoundingBox().minY();
        }
        if (keel == null) return OptionalInt.empty();
        int dy = waterSurfaceY - SHIP_DRAFT - keel;
        OptionalInt arch = archwayFloor(pieces, waterSurfaceY - dy);
        if (arch.isEmpty()) return OptionalInt.of(dy);
        int toSea = waterSurfaceY - (arch.getAsInt() + dy);
        int raise = Math.max(0, Math.min(toSea, SHIP_DRAFT - MIN_KEEL_DEPTH));
        return OptionalInt.of(dy + raise);
    }

    static OptionalInt moor(
            Structure.GenerationContext context, List<StructurePiece> pieces, int waterSurfaceY) {
        Integer firstKeel = null;
        for (StructurePiece piece : pieces) {
            if (!isShip(piece)) continue;
            if (firstKeel != null && firstKeel != piece.getBoundingBox().minY()) {
                return OptionalInt.empty();
            }
            firstKeel = piece.getBoundingBox().minY();
        }
        OptionalInt shifted = shift(pieces, waterSurfaceY);
        if (shifted.isEmpty()) return OptionalInt.of(0);
        int dy = shifted.getAsInt();

        BoundingBox area = placeableArea(context);
        Long2IntOpenHashMap seabed = new Long2IntOpenHashMap();
        seabed.defaultReturnValue(Integer.MIN_VALUE);
        for (StructurePiece piece : pieces) {
            BoundingBox moved = piece.getBoundingBox().moved(0, dy, 0);
            if (!inside(area, moved) || moved.minY() < area.minY() || moved.maxY() > area.maxY()) {
                return OptionalInt.empty();
            }
            boolean ship = isShip(piece);
            int highestFloor = moved.minY() - (ship ? MOORING_CLEARANCE : 0);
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
        for (StructurePiece piece : pieces) piece.move(0, dy, 0);
        return OptionalInt.of(dy);
    }

    /**
     * Where a moved ship may end up. A chunk only places the pieces of a structure start within
     * {@link ChunkStatus#MAX_STRUCTURE_DISTANCE} chunks of it ({@code ChunkPyramid.java:23-28}), so
     * a ship pushed further than that would be placed only as far as the radius reaches and stand
     * in the world half built.
     */
    private static BoundingBox placeableArea(Structure.GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int distance = SectionPos.sectionToBlockCoord(ChunkStatus.MAX_STRUCTURE_DISTANCE);
        return new BoundingBox(
                chunk.getMinBlockX() - distance,
                context.heightAccessor().getMinY(),
                chunk.getMinBlockZ() - distance,
                chunk.getMaxBlockX() + distance,
                context.heightAccessor().getMaxY(),
                chunk.getMaxBlockZ() + distance);
    }

    private static boolean inside(BoundingBox area, BoundingBox box) {
        return box.minX() >= area.minX()
                && box.maxX() <= area.maxX()
                && box.minZ() >= area.minZ()
                && box.maxZ() <= area.maxZ();
    }

    private static boolean hasWaterSurface(
            Structure.GenerationContext context, int x, int z, int waterSurfaceY) {
        NoiseColumn column =
                context.chunkGenerator()
                        .getBaseColumn(x, z, context.heightAccessor(), context.randomState());
        return column.getBlock(waterSurfaceY).getFluidState().is(FluidTags.WATER)
                && column.getBlock(waterSurfaceY + 1).isAir();
    }

    private static int seabed(
            Structure.GenerationContext context, Long2IntOpenHashMap seabed, int x, int z) {
        long key = BlockPos.asLong(x, 0, z);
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
