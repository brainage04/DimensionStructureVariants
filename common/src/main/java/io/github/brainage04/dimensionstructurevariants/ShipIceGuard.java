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

public final class ShipIceGuard {
    static final int FEATURE_REGION_RADIUS = 1;

    private static final ThreadLocal<Placement> CURRENT = new ThreadLocal<>();

    private ShipIceGuard() {}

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

    public static boolean isVanillaIce(final BlockState state) {
        return state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE)
                || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.ICE);
    }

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
