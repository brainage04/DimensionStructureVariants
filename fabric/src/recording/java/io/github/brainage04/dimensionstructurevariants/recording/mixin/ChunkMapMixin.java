package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariantsFilm;
import java.util.stream.Stream;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin implements DimensionStructureVariantsFilm.IStageChunkTracking {
    @Shadow
    protected abstract void applyChunkTrackingView(ServerPlayer player, ChunkTrackingView next);

    @Override
    @Invoker("updateChunkTracking")
    public abstract void dimensionstructurevariants$updateTracking(ServerPlayer player);

    @Override
    @Invoker("allChunksWithAtLeastStatus")
    public abstract Stream<ChunkHolder> dimensionstructurevariants$fullChunks(ChunkStatus status);

    @Inject(method = "updateChunkTracking", at = @At("HEAD"), cancellable = true)
    private void dimensionstructurevariants$trackStage(
            final ServerPlayer player, final CallbackInfo ci) {
        final ChunkTrackingView window = DimensionStructureVariantsFilm.trackingWindow();
        if (window == null) {
            return;
        }
        if (player.getChunkTrackingView() != window) {
            // ChunkMap.java:1115-1116 sends the cache centre only for its circular Positioned view.
            player.connection.send(
                    new ClientboundSetChunkCacheCenterPacket(
                            player.chunkPosition().x(), player.chunkPosition().z()));
            this.applyChunkTrackingView(player, window);
        }
        ci.cancel();
    }
}
