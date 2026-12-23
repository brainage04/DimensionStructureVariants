package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.recording.OrbitCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

// The game keeps built sections in a square around the camera and drops those the camera leaves
// behind (ViewArea.repositionCamera). Around the player, who stands still, all of them stay built.
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @ModifyArg(
            method = "repositionCamera",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/ViewArea;repositionCamera(Lnet/minecraft/core/SectionPos;)Z"))
    private SectionPos repositionCamera$aroundThePlayer(final SectionPos camera) {
        return OrbitCamera.isActive()
                ? SectionPos.of(Minecraft.getInstance().player.position())
                : camera;
    }
}
