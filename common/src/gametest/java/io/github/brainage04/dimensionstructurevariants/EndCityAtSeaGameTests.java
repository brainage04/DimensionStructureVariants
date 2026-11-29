package io.github.brainage04.dimensionstructurevariants;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.structures.EndCityStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * End cities in Overworld oceans stand on the ocean floor and their ship floats at the water
 * surface, as in FloodedEnd; a city on land is vanilla's. The tests ask the structure for starts on
 * the real Overworld terrain of a fixed seed, under a biome source that holds only the ocean, so
 * every chunk is a valid biome for the city and only the terrain decides.
 */
public final class EndCityAtSeaGameTests {
    private static final ResourceKey<Structure> CITY =
            ResourceKey.create(
                    Registries.STRUCTURE, DimensionStructureVariants.of("end_city_overworld"));

    private static final Identifier SHIP = Identifier.withDefaultNamespace("end_city/ship");

    private static final long SEED = 20261129L;

    /** Chunks between probed start chunks, and how many rings of them a search may walk. */
    private static final int PROBE_STEP = 3;

    private static final int MAX_PROBE_RINGS = 60;

    /** Starts a test needs to see of each kind before it can judge the structure. */
    private static final int MIN_STARTS = 3;

    /**
     * How far under the topmost water block the ship's lowest layer lies: FloodedEnd moors its
     * ships there ({@code EndShipMooring.SHIP_DRAFT}), so the hull is in the water and its deck
     * above it.
     */
    private static final int SHIP_DRAFT = 3;

    /** Vanilla's five-by-five placement box: a corner offset of 5 on each rotation's two axes. */
    private static final int BOX_OFFSET = 5;

    /** The start's x and z inside its chunk (vanilla's {@code START_OFFSET_IN_CHUNK}). */
    private static final int START_OFFSET_IN_CHUNK = 7;

    private EndCityAtSeaGameTests() {}

    private record World(
            RegistryAccess registries,
            NoiseBasedChunkGenerator generator,
            RandomState randomState,
            LevelHeightAccessor height,
            StructureTemplateManager templates,
            Structure city) {
        static World of(GameTestHelper helper) {
            var server = helper.getLevel().getServer();
            RegistryAccess registries = server.registryAccess();
            LevelStem stem =
                    registries.lookupOrThrow(Registries.LEVEL_STEM).getValue(LevelStem.OVERWORLD);
            Holder<Biome> ocean =
                    registries.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.OCEAN);
            NoiseBasedChunkGenerator generator =
                    new NoiseBasedChunkGenerator(
                            new FixedBiomeSource(ocean),
                            registries
                                    .lookupOrThrow(Registries.NOISE_SETTINGS)
                                    .getOrThrow(NoiseGeneratorSettings.OVERWORLD));
            RandomState randomState =
                    RandomState.create(
                            registries.lookupOrThrow(Registries.NOISE),
                            SEED,
                            generator.generatorSettings().value());
            return new World(
                    registries,
                    generator,
                    randomState,
                    LevelHeightAccessor.create(
                            stem.type().value().minY(), stem.type().value().height()),
                    server.getStructureTemplateManager(),
                    registries.lookupOrThrow(Registries.STRUCTURE).getValue(CITY));
        }

        Structure.GenerationContext context(ChunkPos chunk) {
            return context(chunk, SEED);
        }

        Structure.GenerationContext context(ChunkPos chunk, long structureSeed) {
            return new Structure.GenerationContext(
                    registries,
                    generator,
                    generator.getBiomeSource(),
                    randomState.createClimateSampler(
                            SamplerContext.builder().enableCaches().build()),
                    randomState,
                    templates,
                    structureSeed,
                    chunk,
                    height,
                    biome -> true);
        }

        int seaLevel() {
            return generator.getSeaLevel();
        }

        int heightAt(Heightmap.Types heightmap, int x, int z) {
            return generator.getFirstOccupiedHeight(x, z, heightmap, height, randomState);
        }

        /** The lowest of the box's four corners, as vanilla offsets them for {@code rotation}. */
        int boxFloor(ChunkPos chunk, Rotation rotation, Heightmap.Types heightmap) {
            int dx = BOX_OFFSET;
            int dz = BOX_OFFSET;
            if (rotation == Rotation.CLOCKWISE_90) {
                dx = -BOX_OFFSET;
            } else if (rotation == Rotation.CLOCKWISE_180) {
                dx = -BOX_OFFSET;
                dz = -BOX_OFFSET;
            } else if (rotation == Rotation.COUNTERCLOCKWISE_90) {
                dz = -BOX_OFFSET;
            }
            int x = chunk.getBlockX(START_OFFSET_IN_CHUNK);
            int z = chunk.getBlockZ(START_OFFSET_IN_CHUNK);
            return Math.min(
                    Math.min(heightAt(heightmap, x, z), heightAt(heightmap, x, z + dz)),
                    Math.min(heightAt(heightmap, x + dx, z), heightAt(heightmap, x + dx, z + dz)));
        }

        /** The lowest of vanilla's four box corners, for each of the four rotations. */
        List<Integer> boxFloors(ChunkPos chunk, Heightmap.Types heightmap) {
            int x = chunk.getBlockX(START_OFFSET_IN_CHUNK);
            int z = chunk.getBlockZ(START_OFFSET_IN_CHUNK);
            List<Integer> floors = new ArrayList<>();
            for (int dx : new int[] {BOX_OFFSET, -BOX_OFFSET}) {
                for (int dz : new int[] {BOX_OFFSET, -BOX_OFFSET}) {
                    floors.add(
                            Math.min(
                                    Math.min(
                                            heightAt(heightmap, x, z),
                                            heightAt(heightmap, x, z + dz)),
                                    Math.min(
                                            heightAt(heightmap, x + dx, z),
                                            heightAt(heightmap, x + dx, z + dz))));
                }
            }
            return floors;
        }
    }

    /** The probed start chunks, nearest the origin first. */
    private static List<ChunkPos> probes() {
        List<ChunkPos> chunks = new ArrayList<>();
        chunks.add(new ChunkPos(0, 0));
        for (int ring = 1; ring <= MAX_PROBE_RINGS; ring++) {
            for (int a = -ring; a <= ring; a++) {
                for (int b : new int[] {-ring, ring}) {
                    chunks.add(new ChunkPos(a * PROBE_STEP, b * PROBE_STEP));
                    chunks.add(new ChunkPos(b * PROBE_STEP, a * PROBE_STEP));
                }
            }
        }
        return chunks;
    }

    private static List<StructurePiece> pieces(Structure.GenerationStub stub) {
        return stub.getPiecesBuilder().build().pieces();
    }

    private static boolean isShip(World world, StructurePiece piece) {
        StructureTemplate ship = world.templates().getOrCreate(SHIP);
        return piece instanceof TemplateStructurePiece template && template.template() == ship;
    }

    /**
     * A start whose chunk has water over the ocean floor stands on that floor, and its ship, when
     * it has one, floats with its keel {@link #SHIP_DRAFT} blocks under the topmost water block of
     * the generator's sea level.
     */
    public static void oceanCitiesStandOnTheSeaFloorAndTheirShipFloatsAtSeaLevel(
            GameTestHelper helper) {
        World world = World.of(helper);
        int waterSurface = world.seaLevel() - 1;
        int oceanStarts = 0;
        int ships = 0;
        for (ChunkPos chunk : probes()) {
            if (oceanStarts >= MIN_STARTS && ships > 0) break;
            int floor =
                    world.heightAt(
                            Heightmap.Types.OCEAN_FLOOR_WG,
                            chunk.getBlockX(START_OFFSET_IN_CHUNK),
                            chunk.getBlockZ(START_OFFSET_IN_CHUNK));
            if (floor >= waterSurface) continue;
            Optional<Structure.GenerationStub> stub =
                    world.city().findValidGenerationPoint(world.context(chunk));
            if (stub.isEmpty()) continue;
            oceanStarts++;
            int y = stub.get().position().getY();
            helper.assertTrue(
                    world.boxFloors(chunk, Heightmap.Types.OCEAN_FLOOR_WG).contains(y),
                    "the city at "
                            + chunk
                            + " must stand on the ocean floor (box floors "
                            + world.boxFloors(chunk, Heightmap.Types.OCEAN_FLOOR_WG)
                            + "), not at y="
                            + y);
            for (StructurePiece piece : pieces(stub.get())) {
                if (!isShip(world, piece)) continue;
                ships++;
                helper.assertValueEqual(
                        piece.getBoundingBox().minY(),
                        waterSurface - SHIP_DRAFT,
                        "the ship at " + chunk + " floats at sea level");
            }
        }
        helper.assertTrue(
                oceanStarts >= MIN_STARTS && ships > 0,
                "the probes held " + oceanStarts + " ocean starts and " + ships + " ships");
        helper.succeed();
    }

    /** Structure seeds tried on one start chunk, each with its own rotation and city. */
    private static final int SEEDS_PER_CHUNK = 24;

    /** Water over the floor, in blocks, from which a chunk is tried for the submerged rule. */
    private static final int DEEP_WATER = 12;

    /**
     * A city whose water over the floor is deeper than the tallest building stands over the surface
     * is not generated: most of it would be under water. The test rebuilds the city the way vanilla
     * builds it, at the ocean floor, and expects the structure to accept exactly the cities that
     * keep half or more of their height over the water.
     */
    public static void oceanCitiesMostlyUnderWaterAreRefused(GameTestHelper helper) {
        World world = World.of(helper);
        int waterSurface = world.seaLevel() - 1;
        StructureTemplate ship = world.templates().getOrCreate(SHIP);
        int refused = 0;
        int accepted = 0;
        for (ChunkPos chunk : probes()) {
            if (refused >= MIN_STARTS && accepted >= MIN_STARTS) break;
            int centre =
                    world.heightAt(
                            Heightmap.Types.OCEAN_FLOOR_WG,
                            chunk.getBlockX(START_OFFSET_IN_CHUNK),
                            chunk.getBlockZ(START_OFFSET_IN_CHUNK));
            if (waterSurface - centre < DEEP_WATER) continue;
            for (long seed = 0; seed < SEEDS_PER_CHUNK; seed++) {
                var context = world.context(chunk, seed);
                Rotation rotation = Rotation.getRandom(context.random());
                int floor = world.boxFloor(chunk, rotation, Heightmap.Types.OCEAN_FLOOR_WG);
                if (floor >= world.boxFloor(chunk, rotation, Heightmap.Types.WORLD_SURFACE_WG)) {
                    continue;
                }
                List<StructurePiece> pieces = new ArrayList<>();
                EndCityPieces.startHouseTower(
                        world.templates(),
                        new BlockPos(
                                chunk.getBlockX(START_OFFSET_IN_CHUNK),
                                floor,
                                chunk.getBlockZ(START_OFFSET_IN_CHUNK)),
                        rotation,
                        pieces,
                        context.random());
                int top = floor;
                for (StructurePiece piece : pieces) {
                    if (piece instanceof TemplateStructurePiece template
                            && template.template() == ship) {
                        continue;
                    }
                    top = Math.max(top, piece.getBoundingBox().maxY());
                }
                boolean keepsHalfOverWater = top - waterSurface >= waterSurface - floor;
                boolean generated =
                        world.city()
                                .findValidGenerationPoint(world.context(chunk, seed))
                                .isPresent();
                helper.assertTrue(
                        generated == keepsHalfOverWater,
                        "the city at "
                                + chunk
                                + " with structure seed "
                                + seed
                                + " (floor "
                                + floor
                                + ", top "
                                + top
                                + ", water surface "
                                + waterSurface
                                + ") must be "
                                + (keepsHalfOverWater ? "generated" : "refused"));
                if (generated) {
                    accepted++;
                } else {
                    refused++;
                }
            }
        }
        helper.assertTrue(
                refused >= MIN_STARTS && accepted >= MIN_STARTS,
                "the probes held " + refused + " refusable and " + accepted + " acceptable cities");
        helper.succeed();
    }

    /**
     * A start whose box has no water over it is a vanilla End city: the same position and the same
     * pieces.
     */
    public static void landEndCitiesAreVanillas(GameTestHelper helper) {
        World world = World.of(helper);
        var vanilla =
                new EndCityStructure(
                        new Structure.StructureSettings(
                                world.city().biomes(),
                                world.city().spawnOverrides(),
                                world.city().step(),
                                world.city().terrainAdaptation()));
        int landStarts = 0;
        for (ChunkPos chunk : probes()) {
            if (landStarts >= MIN_STARTS) break;
            if (world.boxFloors(chunk, Heightmap.Types.OCEAN_FLOOR_WG).stream()
                    .anyMatch(floor -> floor < world.seaLevel())) {
                continue;
            }
            Optional<Structure.GenerationStub> expected =
                    vanilla.findValidGenerationPoint(world.context(chunk));
            Optional<Structure.GenerationStub> actual =
                    world.city().findValidGenerationPoint(world.context(chunk));
            helper.assertTrue(
                    expected.isPresent() == actual.isPresent(),
                    "a land start at "
                            + chunk
                            + " must be accepted exactly where vanilla accepts it");
            if (expected.isEmpty()) continue;
            landStarts++;
            helper.assertValueEqual(
                    actual.get().position(), expected.get().position(), "land start " + chunk);
            List<StructurePiece> want = pieces(expected.get());
            List<StructurePiece> got = pieces(actual.get());
            helper.assertValueEqual(got.size(), want.size(), "piece count of land start " + chunk);
            for (int i = 0; i < want.size(); i++) {
                helper.assertValueEqual(
                        got.get(i).getBoundingBox().toString(),
                        want.get(i).getBoundingBox().toString(),
                        "piece " + i + " of land start " + chunk);
            }
        }
        helper.assertTrue(
                landStarts >= MIN_STARTS, "the probes held " + landStarts + " land starts");
        helper.succeed();
    }
}
