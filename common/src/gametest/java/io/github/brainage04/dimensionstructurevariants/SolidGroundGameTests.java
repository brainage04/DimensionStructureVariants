package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.gametest.ServerGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Shared by both loaders: End island variants must never start over the void. */
public final class SolidGroundGameTests {
    private static final List<ResourceKey<Structure>> END_ISLAND_VARIANTS =
            List.of(
                    ResourceKey.create(
                            Registries.STRUCTURE, DimensionStructureVariants.of("village_end")),
                    ResourceKey.create(
                            Registries.STRUCTURE, DimensionStructureVariants.of("bastion_end")));

    private static final List<ResourceKey<Structure>> ISLAND_UNDER_FOOTPRINT_VARIANTS =
            List.of(
                    ResourceKey.create(
                            Registries.STRUCTURE, DimensionStructureVariants.of("bastion_end")),
                    ResourceKey.create(
                            Registries.STRUCTURE, DimensionStructureVariants.of("fortress_end")));

    /** Chunks between the sampled starts across the outer islands. */
    private static final int OUTER_SAMPLE_STEP = 5;

    /**
     * Generated starts of each kind (island reaches them, island does not) that are enough to judge
     * the refusal. Every generated start measures the island under its pieces, so the sampled
     * chunks are not all generated once both kinds are seen.
     */
    private static final int STARTS_PER_KIND = 8;

    private SolidGroundGameTests() {}

    /**
     * Probes start chunks in the empty ring around the main island (always void) and across the
     * outer islands. Every accepted start must sit above the dimension floor, and the outer islands
     * must still accept some starts so the variants keep generating.
     */
    @ServerGameTest(maxTicks = 200)
    public static void endIslandVariantsOnlyStartOnSolidGround(final GameTestHelper helper) {
        final ServerLevel end = helper.getLevel().getServer().getLevel(Level.END);
        helper.assertTrue(end != null, "The End must be loaded");
        final ChunkGenerator generator = end.getChunkSource().getGenerator();
        final var registries = end.registryAccess();
        final var structures = registries.lookupOrThrow(Registries.STRUCTURE);
        final int floor = end.getMinY();
        final RandomState randomState = end.getChunkSource().randomState();
        for (ResourceKey<Structure> key : END_ISLAND_VARIANTS) {
            final Structure structure = structures.getOrThrow(key).value();
            int acceptedOnIslands = 0;
            for (ChunkPos chunk : sampleChunks()) {
                final Structure.GenerationContext context =
                        new Structure.GenerationContext(
                                registries,
                                generator,
                                generator.getBiomeSource(),
                                randomState.createClimateSampler(
                                        SamplerContext.builder().enableCaches().build()),
                                randomState,
                                end.getServer().getStructureTemplateManager(),
                                end.getSeed(),
                                chunk,
                                end,
                                structure.biomes()::contains);
                final Optional<Structure.GenerationStub> stub =
                        structure.findValidGenerationPoint(context);
                if (stub.isEmpty()) {
                    continue;
                }
                final int startY = stub.get().position().getY();
                helper.assertTrue(
                        startY > floor,
                        key.identifier()
                                + " started over the void at chunk "
                                + chunk
                                + " (y="
                                + startY
                                + ")");
                for (int dx = -32; dx <= 32; dx += 16) {
                    for (int dz = -32; dz <= 32; dz += 16) {
                        final int surface =
                                generator.getFirstOccupiedHeight(
                                        chunk.getMinBlockX() + dx,
                                        chunk.getMinBlockZ() + dz,
                                        net.minecraft.world.level.levelgen.Heightmap.Types
                                                .WORLD_SURFACE_WG,
                                        end,
                                        end.getChunkSource().randomState());
                        helper.assertTrue(
                                surface > floor,
                                key.identifier()
                                        + " accepted an unsupported footprint at chunk "
                                        + chunk);
                    }
                }
                acceptedOnIslands++;
            }
            helper.assertTrue(
                    acceptedOnIslands > 0,
                    key.identifier() + " no longer starts on any sampled End island");
        }
        helper.succeed();
    }

    /**
     * A generated End island start keeps the island under its footprint and under the reach of its
     * terrain adaptation, so adaptation has no island to stretch (owner, 28 Nov 2026: the End
     * bastion "had to extend the island for all of it to fit"). The sampled chunks hold starts at
     * an island's edge that the footprint check rejects: the start point alone accepts them.
     */
    @ServerGameTest(maxTicks = 400)
    public static void endIslandStartsSitOnAnIslandThatReachesThem(final GameTestHelper helper) {
        final ServerLevel end = helper.getLevel().getServer().getLevel(Level.END);
        helper.assertTrue(end != null, "The End must be loaded");
        final ChunkGenerator generator = end.getChunkSource().getGenerator();
        final var registries = end.registryAccess();
        final var structures = registries.lookupOrThrow(Registries.STRUCTURE);
        final RandomState randomState = end.getChunkSource().randomState();
        for (ResourceKey<Structure> key : ISLAND_UNDER_FOOTPRINT_VARIANTS) {
            final Holder<Structure> structure = structures.getOrThrow(key);
            int reaching = 0;
            int perched = 0;
            for (ChunkPos chunk : sampleChunks()) {
                if (reaching >= STARTS_PER_KIND && perched >= STARTS_PER_KIND) {
                    break;
                }
                final Optional<Structure.GenerationStub> stub =
                        structure.value().findValidGenerationPoint(context(end, chunk));
                if (stub.isEmpty()) {
                    continue;
                }
                final StructureStart assembled =
                        new StructureStart(
                                structure.value(), chunk, 0, stub.get().getPiecesBuilder().build());
                if (!assembled.isValid()) {
                    continue;
                }
                final boolean reaches =
                        SolidGround.isLevelUnder(assembled, generator, end, randomState);
                final StructureStart generated =
                        structure
                                .value()
                                .generate(
                                        structure,
                                        end.dimension(),
                                        registries,
                                        generator,
                                        generator.getBiomeSource(),
                                        randomState.createClimateSampler(
                                                SamplerContext.builder().enableCaches().build()),
                                        randomState,
                                        end.getStructureTemplateManager(),
                                        end.getSeed(),
                                        chunk,
                                        0,
                                        end,
                                        biome -> true);
                helper.assertTrue(
                        generated.isValid() == reaches,
                        key.identifier()
                                + " at "
                                + chunk
                                + (reaches
                                        ? " has an island that reaches it but was refused"
                                        : " has an island that does not reach it but was accepted"));
                if (reaches) {
                    reaching++;
                } else {
                    perched++;
                }
            }
            helper.assertTrue(
                    reaching > 0, key.identifier() + " must still start on some sampled island");
            helper.assertTrue(
                    perched > 0,
                    key.identifier()
                            + " must have a sampled start on an island that does not reach it,"
                            + " reaching "
                            + reaching);
        }
        helper.succeed();
    }

    private static Structure.GenerationContext context(
            final ServerLevel end, final ChunkPos chunk) {
        final ChunkGenerator generator = end.getChunkSource().getGenerator();
        final RandomState randomState = end.getChunkSource().randomState();
        return new Structure.GenerationContext(
                end.registryAccess(),
                generator,
                generator.getBiomeSource(),
                randomState.createClimateSampler(SamplerContext.builder().enableCaches().build()),
                randomState,
                end.getStructureTemplateManager(),
                end.getSeed(),
                chunk,
                end,
                biome -> true);
    }

    private static List<ChunkPos> sampleChunks() {
        final List<ChunkPos> chunks = new ArrayList<>();
        // Void ring between the main island and the outer islands (chunk radius < 64).
        for (int radius = 16; radius <= 56; radius += 8) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        chunks.add(new ChunkPos(dx * radius, dz * radius));
                    }
                }
            }
        }
        // Outer islands and the gaps between them.
        for (int x = -128; x <= 128; x += OUTER_SAMPLE_STEP) {
            for (int z = -128; z <= 128; z += OUTER_SAMPLE_STEP) {
                if ((long) x * x + (long) z * z > 72L * 72L) {
                    chunks.add(new ChunkPos(x, z));
                }
            }
        }
        return chunks;
    }
}
