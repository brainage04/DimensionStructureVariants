package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.PictureCapture;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Draws a picture without fog, the environment's and the render distance's. {@code
 * FogRenderer.getBuffer} hands the shaders an empty fog buffer while the game's own fog switch is
 * off (FogRenderer.java:72-74), so the switch follows {@link PictureCapture} before every frame's
 * lookup. The mod's players keep the vanilla fog: this mixin is in the recording source set only.
 */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
    @Shadow private static boolean fogEnabled;

    @Inject(method = "getBuffer", at = @At("HEAD"))
    private void dimensionstructurevariants$followCapture(
            FogRenderer.FogMode mode, CallbackInfoReturnable<?> cir) {
        fogEnabled = !PictureCapture.isActive();
    }
}
