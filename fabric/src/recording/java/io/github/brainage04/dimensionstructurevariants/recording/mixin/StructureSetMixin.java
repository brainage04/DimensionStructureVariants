package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariants;
import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariantsShowcase;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/** Leaves the mod's structures out of the film's plain dimensions. */
@Mixin(StructureSet.class)
abstract class StructureSetMixin {
    @WrapMethod(method = "tryGenerateStructure")
    private static @Nullable StructureStart tryGenerateStructure$plain(
            final Holder<Structure> structure,
            final ChunkGenerator chunkGenerator,
            final HolderGetter.Provider registries,
            final RandomState randomState,
            final StructureTemplateManager templates,
            final long seed,
            final ChunkPos position,
            final LevelHeightAccessor heightAccessor,
            final ResourceKey<Level> level,
            final Climate.Sampler sampler,
            final Operation<@Nullable StructureStart> original) {
        final boolean fromTheMod =
                structure
                        .unwrapKey()
                        .filter(
                                key ->
                                        key.identifier()
                                                .getNamespace()
                                                .equals(DimensionStructureVariants.MOD_ID))
                        .isPresent();
        if (fromTheMod && DimensionStructureVariantsShowcase.isPlain(level)) {
            return null;
        }
        return original.call(
                structure,
                chunkGenerator,
                registries,
                randomState,
                templates,
                seed,
                position,
                heightAccessor,
                level,
                sampler);
    }
}
