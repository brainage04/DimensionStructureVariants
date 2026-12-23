package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariantsShowcase;
import io.github.brainage04.dimensionstructurevariants.recording.OrbitCamera;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// This film is all landscape, so fog hides the hard edge of the loaded world. The recorder removes
// the fog in every film at priority 1000, and this has to come after it.
@Mixin(value = FogRenderer.class, priority = 1100)
abstract class FogRendererMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void setupFog$atTheEdge(
            final Camera camera,
            final int renderDistance,
            final DeltaTracker deltaTracker,
            final float darkenWorldAmount,
            final ClientLevel level,
            final CallbackInfoReturnable<FogData> cir) {
        if (DimensionStructureVariantsShowcase.EDGE_FOG && OrbitCamera.isActive()) {
            final FogData fog = cir.getReturnValue();
            fog.renderDistanceStart = DimensionStructureVariantsShowcase.CLEAR_DISTANCE;
            fog.renderDistanceEnd = DimensionStructureVariantsShowcase.WORLD_EDGE;
            fog.skyEnd = DimensionStructureVariantsShowcase.WORLD_EDGE;
        }
    }
}
