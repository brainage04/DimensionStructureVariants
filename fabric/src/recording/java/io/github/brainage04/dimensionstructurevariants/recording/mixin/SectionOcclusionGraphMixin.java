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

// Start from the camera layer over unloaded chunks because vanilla waits on unloaded chunks and
// only descends |dy| sections (SectionOcclusionGraph.java:215-275,381-383).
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
