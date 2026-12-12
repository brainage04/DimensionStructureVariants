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

// Vanilla drops late keepalives at 15s (ServerCommonPacketListenerImpl.java:80-87,121-123).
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

    // Drop spear hurt flashes: 26.3 copied connection registry omits the spear damage type.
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
