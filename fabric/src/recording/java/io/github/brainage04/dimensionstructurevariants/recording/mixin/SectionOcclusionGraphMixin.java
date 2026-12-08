package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lets the renderer draw a stage from a camera that stands outside the loaded chunks. The recording
 * loads only the structure's chunks and the camera orbits well clear of them, but the occlusion
 * graph starts at the camera's section and waits for its chunk
 * (SectionOcclusionGraph.java:273-275), so nothing would ever be built. A camera over an unloaded
 * chunk starts the graph the way a camera outside the world does
 * (SectionOcclusionGraph.java:215-249), but from the layer of the camera's own height instead of
 * the top or bottom layer: the graph only descends |dy| sections from the camera
 * (SectionOcclusionGraph.java:381-383), so a camera near the sea floor never reached from the top
 * layer would draw nothing.
 */
@Mixin(SectionOcclusionGraph.class)
abstract class SectionOcclusionGraphMixin {
    @Shadow @Final private LongOpenHashSet loadedChunks;

    private boolean dimensionstructurevariants$seedFromCameraLayer;
    private int dimensionstructurevariants$cameraSectionY;

    @WrapOperation(
            method = "initializeQueueForFullUpdate",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/ViewArea;getRenderSection(J)Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;",
                            ordinal = 0))
    private SectionRenderDispatcher.RenderSection dimensionstructurevariants$startFromLoaded(
            final ViewArea area,
            final long sectionNode,
            final Operation<SectionRenderDispatcher.RenderSection> original) {
        this.dimensionstructurevariants$seedFromCameraLayer =
                !this.loadedChunks.contains(ChunkPos.fromSectionNode(sectionNode));
        if (!this.dimensionstructurevariants$seedFromCameraLayer) {
            return original.call(area, sectionNode);
        }
        this.dimensionstructurevariants$cameraSectionY = SectionPos.y(sectionNode);
        return null;
    }

    @WrapOperation(
            method = "initializeQueueForFullUpdate",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/client/renderer/ViewArea;maxSectionY()I",
                            ordinal = 0))
    private int dimensionstructurevariants$seedLayer(
            final ViewArea area, final Operation<Integer> original) {
        if (!this.dimensionstructurevariants$seedFromCameraLayer) {
            return original.call(area);
        }
        return Mth.clamp(
                this.dimensionstructurevariants$cameraSectionY,
                area.minSectionY(),
                original.call(area));
    }
}
