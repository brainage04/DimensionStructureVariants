package io.github.brainage04.dimensionstructurevariants.neoforge;

import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.attachment.AttachmentType;

/** Keeps the ship boxes of a chunk in a serialized NeoForge data attachment. */
final class NeoForgeShipBoxStorage implements ShipBoxes.Storage {
    private final Supplier<AttachmentType<List<BoundingBox>>> boxes;

    NeoForgeShipBoxStorage(Supplier<AttachmentType<List<BoundingBox>>> boxes) {
        this.boxes = boxes;
    }

    @Override
    public List<BoundingBox> get(ChunkAccess chunk) {
        List<BoundingBox> recorded = chunk.getExistingDataOrNull(boxes);
        return recorded == null ? List.of() : recorded;
    }

    @Override
    public void set(ChunkAccess chunk, List<BoundingBox> recorded) {
        chunk.setData(boxes, recorded);
        chunk.markUnsaved();
    }
}
