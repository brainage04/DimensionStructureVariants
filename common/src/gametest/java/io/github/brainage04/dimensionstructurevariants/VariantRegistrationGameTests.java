package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.gametest.ServerGameTest;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Every variant is registered for its target dimension and generates through a structure set. */
public final class VariantRegistrationGameTests {
    private VariantRegistrationGameTests() {}

    @ServerGameTest
    public static void allVariantsAreRegisteredForTheirTargetDimensions(
            final GameTestHelper helper) {
        final var registries = helper.getLevel().registryAccess();
        final var structures = registries.lookupOrThrow(Registries.STRUCTURE);
        final var biomes = registries.lookupOrThrow(Registries.BIOME);
        for (StructureVariantCatalog.Variant variant : StructureVariantCatalog.VARIANTS) {
            final var structure = structures.getOrThrow(variant.structure());
            helper.assertTrue(
                    structure.value().biomes().contains(biomes.getOrThrow(variant.targetBiome())),
                    variant.structure().identifier() + " must target its intended dimension");
            helper.assertTrue(
                    !structure
                            .value()
                            .biomes()
                            .contains(biomes.getOrThrow(variant.excludedBiome())),
                    variant.structure().identifier() + " must not target its source dimension");
        }
        final var structureSets = registries.lookupOrThrow(Registries.STRUCTURE_SET);
        for (var structureSet : StructureVariantCatalog.STRUCTURE_SETS) {
            helper.assertTrue(
                    structureSets.get(structureSet).isPresent(),
                    structureSet.identifier() + " must be registered");
        }
        helper.succeed();
    }

    @ServerGameTest
    public static void allVariantsBelongToNaturalStructureSets(final GameTestHelper helper) {
        final var structureSets =
                helper.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
        final Set<ResourceKey<Structure>> placedStructures = new HashSet<>();
        for (var structureSet : StructureVariantCatalog.STRUCTURE_SETS) {
            structureSets
                    .getOrThrow(structureSet)
                    .value()
                    .structures()
                    .forEach(
                            entry ->
                                    entry.structure().unwrapKey().ifPresent(placedStructures::add));
        }
        for (StructureVariantCatalog.Variant variant : StructureVariantCatalog.VARIANTS) {
            helper.assertTrue(
                    placedStructures.contains(variant.structure()),
                    variant.structure().identifier() + " must belong to a natural structure set");
        }
        helper.succeed();
    }

    /**
     * Fortresses in the End take their biomes from a tag of their own, as vanilla's End city does
     * ({@code BiomeTagsProvider.java:209}), so a datapack can add a biome.
     */
    @ServerGameTest(maxTicks = 200)
    public static void fortressEndTakesItsBiomesFromItsOwnTag(final GameTestHelper helper) {
        final var registries = helper.getLevel().registryAccess();
        final var biomes = registries.lookupOrThrow(Registries.BIOME);
        final var fortress =
                registries
                        .lookupOrThrow(Registries.STRUCTURE)
                        .getOrThrow(
                                ResourceKey.create(
                                        Registries.STRUCTURE,
                                        DimensionStructureVariants.of("fortress_end")))
                        .value();
        final TagKey<Biome> tag =
                TagKey.create(
                        Registries.BIOME,
                        DimensionStructureVariants.of("has_structure/fortress_end"));
        helper.assertTrue(
                fortress.biomes() instanceof HolderSet.Named<Biome> named
                        && named.key().equals(tag),
                "fortress_end must take its biomes from " + tag.location());
        for (ResourceKey<Biome> land :
                List.of(Biomes.END_HIGHLANDS, Biomes.END_MIDLANDS, Biomes.END_BARRENS)) {
            helper.assertTrue(
                    fortress.biomes().contains(biomes.getOrThrow(land)),
                    "fortress_end must generate in " + land.identifier());
        }
        for (ResourceKey<Biome> void_ : List.of(Biomes.THE_END, Biomes.SMALL_END_ISLANDS)) {
            helper.assertTrue(
                    !fortress.biomes().contains(biomes.getOrThrow(void_)),
                    "fortress_end must not generate in " + void_.identifier());
        }
        helper.succeed();
    }
}
