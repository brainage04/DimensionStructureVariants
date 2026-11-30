package io.github.brainage04.dimensionstructurevariants;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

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
 * the feature's region holds ({@code ChunkGenerator.java:361-362,387}).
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

        private Placement(WorldGenLevel level, BlockPos origin) {
            this.level = level;
            this.origin = origin;
        }

        private BoundingBox[] ships() {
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
        BoundingBox[] ships = placement.ships();
        for (int i = 0; i < ships.length; i++) {
            if (ships[i].isInside(pos)) return true;
        }
        return false;
    }

    /**
     * The boxes of the ships of the starts the references of the chunks around {@code origin} name,
     * once each. The references of those chunks are readable in a FEATURES region, but a start only
     * up to {@link ChunkStatus#MAX_STRUCTURE_DISTANCE} chunks from its centre ({@code
     * ChunkPyramid.java:23-28}), while a reference may name one up to that distance from the
     * referencing chunk ({@code ChunkGenerator.java:642-649}). A start the region cannot read lies
     * more than {@link EndShipMooring#SHIP_AREA_CHUNKS} chunks from every chunk of the feature's
     * reach, which a moored ship never leaves, so it holds no ship the feature can touch.
     */
    private static BoundingBox[] shipBoxes(WorldGenLevel level, BlockPos origin) {
        ServerLevel server = level.getLevel();
        WorldGenRegion region = level instanceof WorldGenRegion generating ? generating : null;
        StructureManager structures =
                region != null
                        ? server.structureManager().forWorldGenRegion(region)
                        : server.structureManager();
        List<BoundingBox> boxes = new ArrayList<>();
        ChunkPos.rangeClosed(ChunkPos.containing(origin), FEATURE_REGION_RADIUS)
                .forEach(
                        chunk -> {
                            Map<Structure, LongSet> references =
                                    level.getChunk(
                                                    chunk.x(),
                                                    chunk.z(),
                                                    ChunkStatus.STRUCTURE_REFERENCES)
                                            .getAllReferences();
                            for (Map.Entry<Structure, LongSet> entry : references.entrySet()) {
                                if (!(entry.getKey() instanceof EndCityAtSea)) continue;
                                LongSet readable =
                                        region == null
                                                ? entry.getValue()
                                                : readable(region, entry.getValue());
                                structures.fillStartsForStructure(
                                        entry.getKey(), readable, start -> addShips(start, boxes));
                            }
                        });
        return boxes.toArray(BoundingBox[]::new);
    }

    /** The start references whose chunk {@code region} gives at the status of structure starts. */
    private static LongSet readable(WorldGenRegion region, LongSet references) {
        LongSet readable = new LongOpenHashSet();
        for (long key : references) {
            ChunkPos source = ChunkPos.unpack(key);
            if (region.hasChunk(source.x(), source.z())) readable.add(key);
        }
        return readable;
    }

    private static void addShips(StructureStart start, List<BoundingBox> boxes) {
        for (StructurePiece piece : start.getPieces()) {
            if (!EndShipMooring.isShip(piece)) continue;
            BoundingBox box = piece.getBoundingBox();
            if (!boxes.contains(box)) boxes.add(box);
        }
    }
}
