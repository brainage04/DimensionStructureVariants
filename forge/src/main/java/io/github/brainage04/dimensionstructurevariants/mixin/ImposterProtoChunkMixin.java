package io.github.brainage04.dimensionstructurevariants.mixin;

import io.github.brainage04.dimensionstructurevariants.forge.ForgeShipBoxStorage;
import java.util.List;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ImposterProtoChunk.class)
public abstract class ImposterProtoChunkMixin implements ForgeShipBoxStorage.IHolder {
    @Shadow @Final private LevelChunk wrapped;

    @Override
    public List<BoundingBox> dimensionstructurevariants$getShipBoxes() {
        return ((ForgeShipBoxStorage.IHolder) this.wrapped)
                .dimensionstructurevariants$getShipBoxes();
    }

    @Override
    public void dimensionstructurevariants$setShipBoxes(final List<BoundingBox> boxes) {
        ((ForgeShipBoxStorage.IHolder) this.wrapped).dimensionstructurevariants$setShipBoxes(boxes);
    }
}
