package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the recording's camera player connected while the test holds the client. A client GameTest
 * pauses the client while a long server task runs (loading and placing the next stage can take 45
 * seconds on a loaded test host), so it cannot answer the server's keepalive, which vanilla drops
 * after 15 seconds. The server still sends a keepalive every 15 seconds so the client's 30 second
 * read timeout (Connection.java:433) never fires on a silent connection, and a reply to an earlier
 * challenge is ignored (ServerCommonPacketListenerImpl.java:80-87). Only the client GameTest loads
 * this.
 */
@Mixin(ServerCommonPacketListenerImpl.class)
abstract class ServerCommonPacketListenerImplMixin {
    @Shadow private boolean keepAlivePending;

    @Redirect(
            method = "keepConnectionAlive",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/network/ServerCommonPacketListenerImpl;disconnect(Lnet/minecraft/network/chat/Component;)V",
                            ordinal = 0))
    private void dimensionstructurevariants$sendAnotherKeepAlive(
            final ServerCommonPacketListenerImpl listener, final Component reason) {
        this.keepAlivePending = false;
    }

    @Redirect(
            method = "handleKeepAlive",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/network/ServerCommonPacketListenerImpl;disconnect(Lnet/minecraft/network/chat/Component;)V",
                            ordinal = 0))
    private void dimensionstructurevariants$ignoreLateKeepAlive(
            final ServerCommonPacketListenerImpl listener, final Component reason) {}

    /**
     * Drops the hurt flash of a mob hit by a spear. Minecraft 26.3 registers the spear damage type
     * in code but the copied registry the connection encodes with does not carry it, so the packet
     * fails to encode and vanilla disconnects the camera player: one parched or piglin hitting
     * another mob ended the film. The flash is the only thing lost.
     */
    @Inject(
            method =
                    "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void dimensionstructurevariants$skipDamageEvents(
            final Packet<?> packet, final ChannelFutureListener listener, final CallbackInfo ci) {
        if (packet instanceof ClientboundDamageEventPacket) {
            ci.cancel();
        }
    }
}
