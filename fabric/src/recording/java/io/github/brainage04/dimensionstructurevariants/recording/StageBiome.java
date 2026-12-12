package io.github.brainage04.dimensionstructurevariants.recording;

import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;

// Unloaded client chunks default to plains (LevelReader.java:63, ClientLevel.java:1002), fading sky
// and fog colours.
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
