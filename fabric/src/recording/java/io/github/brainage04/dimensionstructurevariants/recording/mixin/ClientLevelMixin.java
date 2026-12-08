package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.recording.StageBiome;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Answers a film stage's own biome where the client has no chunk, see {@link StageBiome}. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Inject(method = "getUncachedNoiseBiome", at = @At("HEAD"), cancellable = true)
    private void dimensionstructurevariants$stageBiome(
            final int quartX,
            final int quartY,
            final int quartZ,
            final CallbackInfoReturnable<Holder<Biome>> cir) {
        final Holder<Biome> biome = StageBiome.get();
        if (biome != null) {
            cir.setReturnValue(biome);
        }
    }
}
