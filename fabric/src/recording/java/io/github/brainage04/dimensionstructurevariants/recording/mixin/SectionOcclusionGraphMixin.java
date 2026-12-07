package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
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
 * chunk starts the graph the way a camera above the world does
 * (SectionOcclusionGraph.java:215-249): from the top layer, down through the loaded chunks.
 */
@Mixin(SectionOcclusionGraph.class)
abstract class SectionOcclusionGraphMixin {
    @Shadow @Final private LongOpenHashSet loadedChunks;

    @WrapOperation(
            method = "initializeQueueForFullUpdate",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/ViewArea;getRenderSection(J)Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;",
                            ordinal = 0))
    private SectionRenderDispatcher.RenderSection dimensionstructurevariants$startFromLoaded(
            ViewArea area,
            long sectionNode,
            Operation<SectionRenderDispatcher.RenderSection> original) {
        if (!this.loadedChunks.contains(ChunkPos.fromSectionNode(sectionNode))) return null;
        return original.call(area, sectionNode);
    }
}
