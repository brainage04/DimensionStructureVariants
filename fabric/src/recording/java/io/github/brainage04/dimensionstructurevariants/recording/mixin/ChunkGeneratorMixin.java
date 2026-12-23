package io.github.brainage04.dimensionstructurevariants.recording.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariants;
import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariantsShowcase;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;

/** Leaves the mod's structures out of the film's plain dimensions. */
@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
    @WrapMethod(method = "tryGenerateStructure")
    private boolean tryGenerateStructure$plain(
            final StructureSet.StructureSelectionEntry selected,
            final StructureManager structureManager,
            final RegistryAccess registryAccess,
            final RandomState randomState,
            final StructureTemplateManager templates,
            final long seed,
            final ChunkAccess chunk,
            final ChunkPos position,
            final ResourceKey<Level> level,
            final Climate.Sampler sampler,
            final Operation<Boolean> original) {
        final boolean fromTheMod =
                selected.structure()
                        .unwrapKey()
                        .filter(
                                key ->
                                        key.identifier()
                                                .getNamespace()
                                                .equals(DimensionStructureVariants.MOD_ID))
                        .isPresent();
        return !(fromTheMod && DimensionStructureVariantsShowcase.isPlain(level))
                && original.call(
                        selected,
                        structureManager,
                        registryAccess,
                        randomState,
                        templates,
                        seed,
                        chunk,
                        position,
                        level,
                        sampler);
    }
}
