package io.github.brainage04.dimensionstructurevariants.fabric;

import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariants;
import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Keeps the ship boxes of a chunk in a persistent Fabric data attachment. */
final class FabricShipBoxStorage implements ShipBoxes.IStorage {
    private static final AttachmentType<List<BoundingBox>> BOXES =
            AttachmentRegistry.createPersistent(
                    DimensionStructureVariants.of("ship_boxes"), BoundingBox.CODEC.listOf());

    @Override
    public List<BoundingBox> get(final ChunkAccess chunk) {
        final List<BoundingBox> boxes = chunk.getAttached(BOXES);
        return boxes == null ? List.of() : boxes;
    }

    @Override
    public void set(final ChunkAccess chunk, final List<BoundingBox> boxes) {
        chunk.setAttached(BOXES, boxes);
        chunk.markUnsaved();
    }
}
