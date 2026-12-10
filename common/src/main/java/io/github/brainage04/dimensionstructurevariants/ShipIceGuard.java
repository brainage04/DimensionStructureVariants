package io.github.brainage04.dimensionstructurevariants;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Keeps vanilla's ice features out of the box of an End city's ship ({@link EndCityAtSea}). The
 * ship template overwrites everything in its box, air included, when its chunk's FEATURES step
 * places it, which clears the ice the surface rule built before ({@code
 * EndCityPieces.java:385-386}, {@code ChunkStatus.java:25-26}). The iceberg feature and the blue
 * ice feature of a frozen ocean can run after that, in a chunk beside the ship's whose FEATURES
 * step comes later, and fill the box's air with ice. While one of them places blocks, {@link
 * #blocks} tells whether a position lies in the box of such a ship.
 *
 * <p>The ships' boxes are read from the chunks around the feature's origin, which hold the boxes of
 * the ships that touch them ({@link ShipBoxes}).
 */
public final class ShipIceGuard {
    /** The chunks a feature may write into around its origin's chunk (vanilla's region radius). */
    static final int FEATURE_REGION_RADIUS = 1;

    private static final ThreadLocal<Placement> CURRENT = new ThreadLocal<>();

    private ShipIceGuard() {}

    /**
     * One feature run: the ships' boxes are read from the level the first time a block is asked.
     */
    public static final class Placement {
        private final WorldGenLevel level;
        private final BlockPos origin;
        private BoundingBox[] ships;

        private Placement(final WorldGenLevel level, final BlockPos origin) {
            this.level = level;
            this.origin = origin;
        }

        private BoundingBox[] ships() {
            if (this.ships == null) {
                this.ships = shipBoxes(this.level, this.origin);
            }
            return this.ships;
        }
    }

    /**
     * Starts guarding a feature run on {@code level} at {@code origin}.
     *
     * @return the run it interrupts, to give to {@link #restore}; null when there was none
     */
    public static Placement push(final WorldGenLevel level, final BlockPos origin) {
        final Placement previous = CURRENT.get();
        CURRENT.set(new Placement(level, origin));
        return previous;
    }

    public static void restore(final Placement previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    /** The blocks vanilla's frozen ocean builds its ice and snow from. */
    public static boolean isVanillaIce(final BlockState state) {
        return state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE)
                || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.ICE);
    }

    /** Whether {@code pos} lies in the box of an End city ship of the running feature's region. */
    public static boolean blocks(final BlockPos pos) {
        final Placement placement = CURRENT.get();
        if (placement == null) {
            return false;
        }
        final BoundingBox[] ships = placement.ships();
        for (int i = 0; i < ships.length; i++) {
            if (ships[i].isInside(pos)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The boxes of the ships the chunks around {@code origin} hold ({@link ShipBoxes}), once each.
     * A feature writes only into those chunks ({@code ChunkPyramid.java:23-28}), and each chunk
     * holds the box of every ship that touches it, so no start is read.
     */
    private static BoundingBox[] shipBoxes(final WorldGenLevel level, final BlockPos origin) {
        final List<BoundingBox> boxes = new ArrayList<>();
        ChunkPos.rangeClosed(ChunkPos.containing(origin), FEATURE_REGION_RADIUS)
                .forEach(
                        chunk -> {
                            for (BoundingBox box :
                                    ShipBoxes.get(
                                            level.getChunk(
                                                    chunk.x(),
                                                    chunk.z(),
                                                    ChunkStatus.STRUCTURE_REFERENCES))) {
                                if (!boxes.contains(box)) {
                                    boxes.add(box);
                                }
                            }
                        });
        return boxes.toArray(BoundingBox[]::new);
    }
}
