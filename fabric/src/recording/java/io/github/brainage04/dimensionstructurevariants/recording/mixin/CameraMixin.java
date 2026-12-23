package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.ShowcaseCamera;
import io.github.brainage04.dimensionstructurevariants.recording.OrbitCamera;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void alignWithEntity$orbit(final float partialTicks, final CallbackInfo ci) {
        final ShowcaseCamera.Pose pose = OrbitCamera.pose(partialTicks);
        if (pose != null) {
            this.setRotation(pose.yaw(), pose.pitch());
            this.setPosition(pose.x(), pose.y(), pose.z());
        }
    }
}
