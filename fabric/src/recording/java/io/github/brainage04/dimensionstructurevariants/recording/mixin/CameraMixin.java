package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.ShowcaseCamera;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts the recording's camera where {@link ShowcaseCamera} says, every frame. */
@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void dimensionstructurevariants$fly(final float partialTicks, final CallbackInfo ci) {
        final ShowcaseCamera.Pose pose = ShowcaseCamera.framePose();
        if (pose == null) {
            return;
        }
        this.setRotation(pose.yaw(), pose.pitch());
        this.setPosition(pose.x(), pose.y(), pose.z());
        // What the game's own camera holds now is what this frame is drawn from.
        final Camera camera = (Camera) (Object) this;
        ShowcaseCamera.applied(
                camera.position().x,
                camera.position().y,
                camera.position().z,
                camera.yRot(),
                camera.xRot());
    }
}
