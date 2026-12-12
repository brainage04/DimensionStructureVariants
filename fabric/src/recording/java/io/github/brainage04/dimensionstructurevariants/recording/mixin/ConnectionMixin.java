package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.timeout.TimeoutException;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
abstract class ConnectionMixin {
    @Inject(method = "exceptionCaught", at = @At("HEAD"), cancellable = true)
    private void dimensionstructurevariants$ignoreReadTimeout(
            final ChannelHandlerContext ctx, final Throwable cause, final CallbackInfo ci) {
        if (cause instanceof TimeoutException) {
            ci.cancel();
        }
    }
}
