package io.github.brainage04.dimensionstructurevariants.mixin;

import io.github.brainage04.dimensionstructurevariants.forge.ForgeShipBoxStorage;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SerializableChunkData.class)
public final class SerializableChunkDataMixin {
    @Shadow @Final private CompoundTag structureData;

    @Inject(method = "copyOf", at = @At("RETURN"))
    private static void copyOf$writeShipBoxes(
            final ServerLevel level,
            final ChunkAccess chunk,
            final CallbackInfoReturnable<SerializableChunkData> cir) {
        final List<BoundingBox> boxes =
                ((ForgeShipBoxStorage.IHolder) chunk).dimensionstructurevariants$getShipBoxes();
        if (!boxes.isEmpty()) {
            ForgeShipBoxStorage.CODEC
                    .encodeStart(NbtOps.INSTANCE, boxes)
                    .result()
                    .ifPresent(
                            tag ->
                                    cir.getReturnValue()
                                            .structureData()
                                            .put(ForgeShipBoxStorage.NBT_KEY, tag));
        }
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void read$readShipBoxes(
            final ServerLevel level,
            final PoiManager poiManager,
            final RegionStorageInfo regionStorageInfo,
            final ChunkPos chunkPos,
            final CallbackInfoReturnable<ProtoChunk> cir) {
        final Tag tag = this.structureData.get(ForgeShipBoxStorage.NBT_KEY);
        if (tag != null) {
            ForgeShipBoxStorage.CODEC
                    .parse(NbtOps.INSTANCE, tag)
                    .result()
                    .ifPresent(
                            boxes ->
                                    ((ForgeShipBoxStorage.IHolder) cir.getReturnValue())
                                            .dimensionstructurevariants$setShipBoxes(
                                                    List.copyOf(boxes)));
        }
    }
}
