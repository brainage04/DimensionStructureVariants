package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.PlacementGallery;
import net.minecraft.server.level.ChunkTrackingView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Send every corner of the same square, not Minecraft's normal disc around the viewer. */
@Mixin(ChunkTrackingView.class)
interface GalleryTrackingMixin {
    @Inject(method = "isWithinDistance", at = @At("HEAD"), cancellable = true)
    private static void gallery$square(
            final int cx,
            final int cz,
            final int distance,
            final int x,
            final int z,
            final boolean border,
            final CallbackInfoReturnable<Boolean> result) {
        final int radius = PlacementGallery.radius();
        if (radius > 0 && distance == radius) {
            result.setReturnValue(Math.max(Math.abs(x - cx), Math.abs(z - cz)) <= radius);
        }
    }
}
