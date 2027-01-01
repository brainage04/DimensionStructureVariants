package io.github.brainage04.dimensionstructurevariants.neoforge;

import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import java.util.List;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.attachment.AttachmentType;

final class NeoForgeShipBoxStorage implements ShipBoxes.IStorage {
    static final AttachmentType<List<BoundingBox>> BOXES =
            AttachmentType.builder(() -> List.<BoundingBox>of())
                    .serialize(BoundingBox.CODEC.listOf().fieldOf("boxes"))
                    .build();

    @Override
    public List<BoundingBox> get(final ChunkAccess chunk) {
        final List<BoundingBox> boxes = chunk.getExistingDataOrNull(BOXES);
        return boxes == null ? List.of() : boxes;
    }

    @Override
    public void set(final ChunkAccess chunk, final List<BoundingBox> boxes) {
        chunk.setData(BOXES, boxes);
        chunk.markUnsaved();
    }
}
