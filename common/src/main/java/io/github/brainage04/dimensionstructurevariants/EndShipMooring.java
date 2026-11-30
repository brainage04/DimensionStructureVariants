package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.mixin.TemplateStructurePieceAccess;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;

/**
 * Floats an End city's ship at the water surface instead of at the height of the bridge that
 * carries it, ported from FloodedEnd's {@code EndShipMooring}. A ship that no mooring in reach can
 * float is not left at the bridge's height: the city is refused.
 */
public final class EndShipMooring {
    static final Identifier SHIP_TEMPLATE = Identifier.withDefaultNamespace("end_city/ship");

    /** How far under the topmost water block the ship's lowest layer lies (FloodedEnd's value). */
    static final int SHIP_DRAFT = 3;

    /**
     * How far a ship may move to find water deep enough (FloodedEnd measured moorings that need 1
     * to 14 blocks). A small reach also keeps a moored ship inside the neighbourhood its city's
     * structure start was saved with.
     */
    private static final int MOORING_REACH = 48;

    private static final int MOORING_STEP = 8;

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

    /**
     * Moves the city's ship to float at {@code waterSurfaceY}.
     *
     * @return whether every ship of the city found a mooring; when it did not, the ship still lies
     *     at the height of its bridge and the city must not be generated
     */
    static boolean moor(
            Structure.GenerationContext context, List<StructurePiece> pieces, int waterSurfaceY) {
        int keelY = waterSurfaceY - SHIP_DRAFT;
        for (StructurePiece piece : pieces) {
            if (!isShip(piece)) continue;
            TemplateStructurePiece template = (TemplateStructurePiece) piece;
            BlockPos current = template.templatePosition();
            Optional<BlockPos> mooring = findMooring(context, template, keelY);
            if (mooring.isEmpty()) return false;
            BlockPos target = mooring.get();
            piece.move(
                    target.getX() - current.getX(),
                    target.getY() - current.getY(),
                    target.getZ() - current.getZ());
        }
        return true;
    }

    /**
     * How many chunks from its start's chunk a ship may float. A chunk only places the pieces of a
     * structure start within {@link ChunkStatus#MAX_STRUCTURE_DISTANCE} chunks of it, so a ship
     * pushed further would be placed only as far as the radius reaches and stand in the world half
     * built. The area is {@link ShipIceGuard#FEATURE_REGION_RADIUS} chunks smaller: the FEATURES
     * step of a chunk reads starts only up to that distance and writes into the chunks around it,
     * so every start with a ship in the reach of a feature lies within what the step can read.
     */
    static final int SHIP_AREA_CHUNKS =
            ChunkStatus.MAX_STRUCTURE_DISTANCE - ShipIceGuard.FEATURE_REGION_RADIUS;

    private static BoundingBox placeableArea(Structure.GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int distance = SectionPos.sectionToBlockCoord(SHIP_AREA_CHUNKS);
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

    private static Optional<BlockPos> findMooring(
            Structure.GenerationContext context, TemplateStructurePiece ship, int keelY) {
        BlockPos origin = ship.templatePosition();
        BoundingBox hull = ship.getBoundingBox();
        BoundingBox area = placeableArea(context);
        Long2IntOpenHashMap seabed = new Long2IntOpenHashMap();
        seabed.defaultReturnValue(Integer.MIN_VALUE);
        for (int reach = 0; reach <= MOORING_REACH; reach += MOORING_STEP) {
            for (int dz = -reach; dz <= reach; dz += MOORING_STEP) {
                for (int dx = -reach; dx <= reach; dx += MOORING_STEP) {
                    if (reach > 0 && Math.abs(dx) != reach && Math.abs(dz) != reach) continue;
                    BoundingBox moved = hull.moved(dx, 0, dz);
                    if (inside(area, moved) && floats(context, seabed, moved, keelY)) {
                        return Optional.of(origin.offset(dx, keelY - origin.getY(), dz));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static boolean floats(
            Structure.GenerationContext context,
            Long2IntOpenHashMap seabed,
            BoundingBox hull,
            int keelY) {
        for (int x = hull.minX(); x <= hull.maxX(); x++) {
            for (int z = hull.minZ(); z <= hull.maxZ(); z++) {
                if (seabed(context, seabed, x, z) > keelY - MOORING_CLEARANCE) return false;
            }
        }
        return true;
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
