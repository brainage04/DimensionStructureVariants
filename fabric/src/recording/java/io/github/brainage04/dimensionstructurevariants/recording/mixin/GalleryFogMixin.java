package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.GalleryFrame;
import io.github.brainage04.dimensionstructurevariants.PlacementGallery;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
abstract class GalleryFogMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void gallery$fade(final CallbackInfoReturnable<FogData> result) {
        final GalleryFrame frame = PlacementGallery.frame();
        if (frame != null) {
            final FogData fog = result.getReturnValue();
            // Move environmental fog beyond the scene and pass the horizontal offset in
            // those two uniforms. GalleryTerrainMixin reads them in the terrain vertex shader.
            fog.environmentalStart = (float) (2048 + frame.eye().x - frame.centre().x);
            fog.environmentalEnd = (float) (4096 + frame.eye().z - frame.centre().z);
            fog.renderDistanceEnd = (PlacementGallery.radius() - 1) * 16;
            fog.renderDistanceStart = fog.renderDistanceEnd - 32;
        }
    }
}
