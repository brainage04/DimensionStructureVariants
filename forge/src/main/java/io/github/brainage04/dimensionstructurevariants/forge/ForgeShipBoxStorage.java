package io.github.brainage04.dimensionstructurevariants.forge;

import com.mojang.serialization.Codec;
import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import java.util.List;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class ForgeShipBoxStorage implements ShipBoxes.IStorage {
    public static final String NBT_KEY = "dimensionstructurevariants:ship_boxes";
    public static final Codec<List<BoundingBox>> CODEC = BoundingBox.CODEC.listOf();

    public interface IHolder {
        List<BoundingBox> dimensionstructurevariants$getShipBoxes();

        void dimensionstructurevariants$setShipBoxes(List<BoundingBox> boxes);
    }

    @Override
    public List<BoundingBox> get(final ChunkAccess chunk) {
        return ((IHolder) chunk).dimensionstructurevariants$getShipBoxes();
    }

    @Override
    public void set(final ChunkAccess chunk, final List<BoundingBox> boxes) {
        ((IHolder) chunk).dimensionstructurevariants$setShipBoxes(boxes);
        chunk.markUnsaved();
    }
}
