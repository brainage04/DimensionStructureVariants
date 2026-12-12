package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import it.unimi.dsi.fastutil.objects.Object2ObjectArrayMap;
import net.minecraft.client.resources.sounds.BiomeAmbientSoundsHandler;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Streamed ambient loops starve during stage loads and stay silent unless dropped from loopSounds
// (Channel.java:123-149, BiomeAmbientSoundsHandler.java:48-61).
@Mixin(BiomeAmbientSoundsHandler.class)
abstract class AmbientLoopKeeperMixin {
    private static final int DEAD_TICKS_BEFORE_RESTART = 5;

    @Shadow
    private Object2ObjectArrayMap<Holder<SoundEvent>, BiomeAmbientSoundsHandler.LoopSoundInstance>
            loopSounds;

    @Shadow private Holder<SoundEvent> previousLoopSound;

    @Shadow private SoundManager soundManager;

    private int dimensionstructurevariants$deadTicks;

    @Inject(method = "tick", at = @At("TAIL"))
    private void dimensionstructurevariants$restartDroppedLoop(final CallbackInfo ci) {
        final BiomeAmbientSoundsHandler.LoopSoundInstance instance =
                this.previousLoopSound == null ? null : this.loopSounds.get(this.previousLoopSound);
        if (instance == null || instance.isStopped() || this.soundManager.isActive(instance)) {
            this.dimensionstructurevariants$deadTicks = 0;
            return;
        }
        if (++this.dimensionstructurevariants$deadTicks < DEAD_TICKS_BEFORE_RESTART) {
            return;
        }
        this.dimensionstructurevariants$deadTicks = 0;
        this.loopSounds.remove(this.previousLoopSound);
        System.out.println(
                "[DSV] the sound engine dropped this stage's ambient loop ("
                        + this.previousLoopSound.getRegisteredName()
                        + "), restarted it");
        this.previousLoopSound = null;
    }
}
