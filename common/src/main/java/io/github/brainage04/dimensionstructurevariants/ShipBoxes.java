package io.github.brainage04.dimensionstructurevariants;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

// FEATURES only reads starts within MAX_STRUCTURE_DISTANCE, so ship boxes are recorded in
// STRUCTURE_REFERENCES (ChunkPyramid.java:14,23-28, ChunkGenerator.java:633-650).
public final class ShipBoxes {
    public interface IStorage {
        List<BoundingBox> get(ChunkAccess chunk);

        void set(ChunkAccess chunk, List<BoundingBox> boxes);
    }

    private static IStorage storage;

    private ShipBoxes() {}

    public static void install(final IStorage loaderStorage) {
        storage = loaderStorage;
    }

    public static List<BoundingBox> get(final ChunkAccess chunk) {
        return storage.get(chunk);
    }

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
