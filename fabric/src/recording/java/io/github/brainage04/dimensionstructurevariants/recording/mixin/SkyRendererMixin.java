package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.PictureCapture;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Leaves the sun out of a palette picture. A picture looks steeply down at the loaded ground and
 * the sun, which the client puts at the bottom of the sky here, would show as a white square under
 * the world ({@code SkyRenderer.renderSun}, SkyRenderer.java:215).
 */
@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
    @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true)
    private void dimensionstructurevariants$noSun(CallbackInfo ci) {
        if (PictureCapture.isActive()) ci.cancel();
    }
}
