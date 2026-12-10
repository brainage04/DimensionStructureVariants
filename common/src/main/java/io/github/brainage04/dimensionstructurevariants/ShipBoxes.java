package io.github.brainage04.dimensionstructurevariants;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * The boxes of the End city ships that touch a chunk, kept on the chunk so that a FEATURES step
 * finds the ships around its centre without reading their starts.
 *
 * <p>A FEATURES step reads starts only up to {@link ChunkStatus#MAX_STRUCTURE_DISTANCE} chunks from
 * its centre ({@code ChunkPyramid.java:23-28}, {@code WorldGenRegion.java:131-163}) and writes into
 * the chunks around it ({@code ChunkPyramid.java:23-28}, {@code WorldGenRegion.java:299-328}). A
 * ship can lie that many chunks from its start, so the ship in a neighbouring chunk can belong to a
 * start the step cannot read. The STRUCTURE_REFERENCES step of that neighbour can: it reads the
 * starts up to that distance around the chunk ({@code ChunkPyramid.java:14}), and a start's box
 * reaches the chunk only if it is referenced from there ({@code ChunkGenerator.java:633-650}). The
 * loader keeps the recorded boxes in a chunk attachment that is saved with the chunk.
 */
public final class ShipBoxes {
    /** Where a loader keeps the boxes of a chunk. */
    public interface IStorage {
        /** The boxes recorded on {@code chunk}; empty when none were. */
        List<BoundingBox> get(ChunkAccess chunk);

        void set(ChunkAccess chunk, List<BoundingBox> boxes);
    }

    private static IStorage storage;

    private ShipBoxes() {}

    /** Sets the loader's storage, once, before any chunk generates. */
    public static void install(final IStorage loaderStorage) {
        storage = loaderStorage;
    }

    public static List<BoundingBox> get(final ChunkAccess chunk) {
        return storage.get(chunk);
    }

    /**
     * Records on {@code chunk}, whose structure references were just made, the boxes of the ships
     * of the starts it references that intersect it.
     */
    public static void record(final StructureManager structures, final ChunkAccess chunk) {
        final List<BoundingBox> boxes = new ArrayList<>();
        final ChunkPos pos = chunk.getPos();
        for (Map.Entry<Structure, LongSet> entry : chunk.getAllReferences().entrySet()) {
            if (!(entry.getKey() instanceof EndCityAtSea)) {
                continue;
            }
            structures.fillStartsForStructure(
                    entry.getKey(), entry.getValue(), start -> addShips(start, pos, boxes));
        }
        if (!boxes.isEmpty()) {
            storage.set(chunk, List.copyOf(boxes));
        }
    }

    private static void addShips(
            final StructureStart start, final ChunkPos chunk, final List<BoundingBox> boxes) {
        for (StructurePiece piece : start.getPieces()) {
            if (!EndShipMooring.isShip(piece)) {
                continue;
            }
            final BoundingBox box = piece.getBoundingBox();
            if (box.intersects(
                            chunk.getMinBlockX(),
                            chunk.getMinBlockZ(),
                            chunk.getMaxBlockX(),
                            chunk.getMaxBlockZ())
                    && !boxes.contains(box)) {
                boxes.add(box);
            }
        }
    }
}
