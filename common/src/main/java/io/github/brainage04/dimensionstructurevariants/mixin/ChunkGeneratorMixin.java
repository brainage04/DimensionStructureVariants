package io.github.brainage04.dimensionstructurevariants.mixin;

import io.github.brainage04.dimensionstructurevariants.ShipBoxes;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records the boxes of the End city ships that touch a chunk once its structure references exist
 * ({@link ShipBoxes}). {@code createReferences} is the step that reads the starts up to eight
 * chunks around the chunk, which a later FEATURES step of a neighbouring chunk may not ({@code
 * ChunkGenerator.java:633-650}, {@code ChunkPyramid.java:14}).
 */
@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
    @Inject(method = "createReferences", at = @At("TAIL"))
    private void createReferences$recordShips(
            final WorldGenLevel level,
            final StructureManager structureManager,
            final ChunkAccess centerChunk,
            final CallbackInfo callback) {
        ShipBoxes.record(structureManager, centerChunk);
    }
}
