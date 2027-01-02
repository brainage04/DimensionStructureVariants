package io.github.brainage04.dimensionstructurevariants.mixin;

import io.github.brainage04.dimensionstructurevariants.forge.ForgeShipBoxStorage;
import java.util.List;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ChunkAccess.class)
public abstract class ChunkAccessMixin implements ForgeShipBoxStorage.IHolder {
    @Unique private List<BoundingBox> dimensionstructurevariants$shipBoxes = List.of();

    @Override
    public List<BoundingBox> dimensionstructurevariants$getShipBoxes() {
        return this.dimensionstructurevariants$shipBoxes;
    }

    @Override
    public void dimensionstructurevariants$setShipBoxes(final List<BoundingBox> boxes) {
        this.dimensionstructurevariants$shipBoxes = boxes == null ? List.of() : boxes;
    }
}
