package io.github.brainage04.dimensionstructurevariants.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.brainage04.dimensionstructurevariants.DimensionStructureVariants;
import io.github.brainage04.dimensionstructurevariants.SolidGround;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Structure.class)
abstract class StructureMixin {
    @Unique
    private static final ResourceKey<Structure> dimensionstructurevariants$NETHER_CITY =
            ResourceKey.create(
                    Registries.STRUCTURE, DimensionStructureVariants.of("end_city_nether"));

    @WrapMethod(method = "generate")
    private StructureStart generate$requireLevelGround(
            final Holder<Structure> selected,
            final ResourceKey<Level> dimension,
            final RegistryAccess registryAccess,
            final ChunkGenerator chunkGenerator,
            final BiomeSource biomeSource,
            final Climate.Sampler climateSampler,
            final RandomState randomState,
            final StructureTemplateManager structureTemplateManager,
            final long seed,
            final ChunkPos sourceChunkPos,
            final int references,
            final LevelHeightAccessor heightAccessor,
            final Predicate<Holder<Biome>> validBiome,
            final Operation<StructureStart> original) {
        final StructureStart start =
                original.call(
                        selected,
                        dimension,
                        registryAccess,
                        chunkGenerator,
                        biomeSource,
                        climateSampler,
                        randomState,
                        structureTemplateManager,
                        seed,
                        sourceChunkPos,
                        references,
                        heightAccessor,
                        validBiome);
        if (start.isValid()
                && selected.is(SolidGround.REQUIRES_ISLAND_UNDER_FOOTPRINT)
                && !SolidGround.isLevelUnder(start, chunkGenerator, heightAccessor, randomState)) {
            return StructureStart.INVALID_START;
        }
        if (start.isValid() && selected.is(dimensionstructurevariants$NETHER_CITY)) {
            // EndCityStructure.java:33 samples the occupied surface, one below the first free
            // block (ChunkGenerator.java:683-690). Move the whole city before its bounds are
            // cached.
            for (var piece : start.getPieces()) {
                piece.move(0, 1, 0);
            }
        }
        return start;
    }
}
