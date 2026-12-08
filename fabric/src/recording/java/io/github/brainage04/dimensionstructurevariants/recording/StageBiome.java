package io.github.brainage04.dimensionstructurevariants.recording;

import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;

/**
 * The biome the camera sees wherever the client has no chunk. The recording loads only the
 * structure's chunks, so the camera orbits over unloaded ground, where the client answers with the
 * plains biome (LevelReader.java:63 and ClientLevel.java:1002) and its fog and sky colours fade
 * into the plains' as the camera moves. A film stage sets its own biome here instead.
 */
public final class StageBiome {
    private static final AtomicReference<@Nullable Holder<Biome>> BIOME = new AtomicReference<>();

    private StageBiome() {}

    public static void set(final Holder<Biome> biome) {
        BIOME.set(biome);
    }

    public static @Nullable Holder<Biome> get() {
        return BIOME.get();
    }
}
