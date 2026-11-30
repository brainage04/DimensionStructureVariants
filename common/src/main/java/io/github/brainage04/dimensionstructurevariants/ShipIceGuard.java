package io.github.brainage04.dimensionstructurevariants;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Keeps vanilla's ice features out of the box of an End city's ship ({@link EndCityAtSea}). The
 * ship template overwrites everything in its box, air included, when its chunk's FEATURES step
 * places it, which clears the ice the surface rule built before ({@code
 * EndCityPieces.java:385-386}, {@code ChunkStatus.java:25-26}). The iceberg feature and the blue
 * ice feature of a frozen ocean can run after that, in a chunk beside the ship's whose FEATURES
 * step comes later, and fill the box's air with ice. While one of them places blocks, {@link
 * #blocks} tells whether a position lies in the box of such a ship.
 *
 * <p>The ships are found as vanilla finds the structures at a position: from the structure
 * references of the chunks around the feature's origin ({@code StructureManager.java:50-62}), which
 * the feature's region holds, as {@code ChunkGenerator.applyBiomeDecoration} does for its
 * structures ({@code ChunkGenerator.java:361-362,387}).
 */
public final class ShipIceGuard {
    /** The chunks a feature may write into around its origin's chunk (vanilla's region radius). */
    private static final int FEATURE_REGION_RADIUS = 1;

    private static final ThreadLocal<Placement> CURRENT = new ThreadLocal<>();

    private ShipIceGuard() {}

    /**
     * One feature run: the ships' boxes are read from the level the first time a block is asked.
     */
    public static final class Placement {
        private final WorldGenLevel level;
        private final BlockPos origin;
        private List<BoundingBox> ships;

        private Placement(WorldGenLevel level, BlockPos origin) {
            this.level = level;
            this.origin = origin;
        }

        private List<BoundingBox> ships() {
            if (ships == null) ships = shipBoxes(level, origin);
            return ships;
        }
    }

    /**
     * Starts guarding a feature run on {@code level} at {@code origin}.
     *
     * @return the run it interrupts, to give to {@link #restore}; null when there was none
     */
    public static Placement push(WorldGenLevel level, BlockPos origin) {
        Placement previous = CURRENT.get();
        CURRENT.set(new Placement(level, origin));
        return previous;
    }

    public static void restore(Placement previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    /** The blocks vanilla's frozen ocean builds its ice and snow from. */
    public static boolean isVanillaIce(BlockState state) {
        return state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE)
                || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.ICE);
    }

    /** Whether {@code pos} lies in the box of an End city ship of the running feature's region. */
    public static boolean blocks(BlockPos pos) {
        Placement placement = CURRENT.get();
        if (placement == null) return false;
        for (BoundingBox ship : placement.ships()) {
            if (ship.isInside(pos)) return true;
        }
        return false;
    }

    private static List<BoundingBox> shipBoxes(WorldGenLevel level, BlockPos origin) {
        ServerLevel server = level.getLevel();
        StructureManager structures =
                level instanceof WorldGenRegion region
                        ? server.structureManager().forWorldGenRegion(region)
                        : server.structureManager();
        StructureTemplate ship =
                server.getServer()
                        .getStructureTemplateManager()
                        .getOrCreate(EndShipMooring.SHIP_TEMPLATE);
        List<BoundingBox> boxes = new ArrayList<>();
        ChunkPos.rangeClosed(ChunkPos.containing(origin), FEATURE_REGION_RADIUS)
                .forEach(
                        chunk -> {
                            for (StructureStart start :
                                    structures.startsForStructure(
                                            chunk.x(),
                                            chunk.z(),
                                            structure -> structure instanceof EndCityAtSea)) {
                                for (StructurePiece piece : start.getPieces()) {
                                    if (EndShipMooring.isShip(piece, ship)) {
                                        boxes.add(piece.getBoundingBox());
                                    }
                                }
                            }
                        });
        return boxes;
    }
}
