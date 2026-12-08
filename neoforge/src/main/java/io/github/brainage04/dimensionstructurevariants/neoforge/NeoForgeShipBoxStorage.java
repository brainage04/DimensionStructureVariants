package io.github.brainage04.dimensionstructurevariants.neoforge;

import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.attachment.AttachmentType;

/** Keeps the ship boxes of a chunk in a serialized NeoForge data attachment. */
final class NeoForgeShipBoxStorage implements ShipBoxes.IStorage {
    private final Supplier<AttachmentType<List<BoundingBox>>> boxes;

    NeoForgeShipBoxStorage(final Supplier<AttachmentType<List<BoundingBox>>> boxes) {
        this.boxes = boxes;
    }

    @Override
    public List<BoundingBox> get(final ChunkAccess chunk) {
        final List<BoundingBox> recorded = chunk.getExistingDataOrNull(this.boxes);
        return recorded == null ? List.of() : recorded;
    }

    @Override
    public void set(final ChunkAccess chunk, final List<BoundingBox> recorded) {
        chunk.setData(this.boxes, recorded);
        chunk.markUnsaved();
    }
}
