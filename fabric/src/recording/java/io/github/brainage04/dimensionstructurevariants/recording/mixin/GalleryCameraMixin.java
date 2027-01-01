package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.GalleryFrame;
import io.github.brainage04.dimensionstructurevariants.PlacementGallery;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the spectator (and therefore chunk tickets) over the structure, not over the lens. */
@Mixin(Camera.class)
abstract class GalleryCameraMixin {
    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void gallery$align(final float partialTick, final CallbackInfo ci) {
        final GalleryFrame frame = PlacementGallery.frame();
        if (frame != null) {
            this.setPosition(frame.eye());
            this.setRotation(frame.yaw(), frame.pitch());
        }
    }
}
