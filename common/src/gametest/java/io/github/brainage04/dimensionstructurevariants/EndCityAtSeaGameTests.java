package io.github.brainage04.dimensionstructurevariants;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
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
    static final int MIN_STARTS = 3;

    /**
     * How far under the topmost water block the ship's lowest layer lies: FloodedEnd moors its
     * ships there ({@code EndShipMooring.SHIP_DRAFT}), so the hull is in the water and its deck
     * above it.
     */
    static final int SHIP_DRAFT = 3;

    /** Vanilla's five-by-five placement box: a corner offset of 5 on each rotation's two axes. */
    private static final int BOX_OFFSET = 5;

    /** The start's x and z inside its chunk (vanilla's {@code START_OFFSET_IN_CHUNK}). */
    static final int START_OFFSET_IN_CHUNK = 7;

    private EndCityAtSeaGameTests() {}

    /**
     * Horizontal reach of a vanilla iceberg from its origin ({@code IcebergFeature.java:31,42-44}).
     */
    static final int ICEBERG_REACH = 11;

    record World(
            RegistryAccess registries,
            NoiseBasedChunkGenerator generator,
            RandomState randomState,
            LevelHeightAccessor height,
            StructureTemplateManager templates,
            Structure city) {
        /** The real Overworld terrain of {@link #SEED}, under a biome source of the ocean only. */
        static World of(GameTestHelper helper) {
            RegistryAccess registries = helper.getLevel().getServer().registryAccess();
            return build(
                    helper,
                    new FixedBiomeSource(
                            registries.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.OCEAN)),
                    registries
                            .lookupOrThrow(Registries.NOISE_SETTINGS)
                            .getOrThrow(NoiseGeneratorSettings.OVERWORLD));
        }

        /**
         * A generator of the Overworld's noise settings whose floor is flat: solid up to {@code
         * waterDepth} blocks under the topmost block of the default fluid, which fills the rest up
         * to the sea level.
         */
        // deprecated-api: the record has no copy method, so its deprecated disableMobGeneration is
        // read
        @SuppressWarnings("deprecation")
        static World flat(
                GameTestHelper helper, BiomeSource biomes, int waterDepth, BlockState fluid) {
            NoiseGeneratorSettings overworld =
                    helper.getLevel()
                            .getServer()
                            .registryAccess()
                            .lookupOrThrow(Registries.NOISE_SETTINGS)
                            .getOrThrow(NoiseGeneratorSettings.OVERWORLD)
                            .value();
            int topSolidY = overworld.seaLevel() - 1 - waterDepth;
            NoiseRouter router = overworld.noiseRouter();
            NoiseGeneratorSettings flat =
                    new NoiseGeneratorSettings(
                            overworld.noiseSettings(),
                            overworld.defaultBlock(),
                            fluid,
                            new NoiseRouter(
                                    router.temperature(),
                                    router.vegetation(),
                                    router.continents(),
                                    router.erosion(),
                                    router.depth(),
                                    router.ridges(),
                                    router.chunkSurfaceLevel(),
                                    DensityFunctions.yClampedGradient(
                                            topSolidY, topSolidY + 1, 1.0F, -1.0F)),
                            overworld.materialRule(),
                            overworld.spawnTarget(),
                            overworld.seaLevel(),
                            overworld.disableMobGeneration(),
                            Optional.empty(),
                            overworld.useLegacyRandomSource(),
                            overworld.debugFunctions());
            return build(helper, biomes, Holder.direct(flat));
        }

        private static World build(
                GameTestHelper helper,
                BiomeSource biomes,
                Holder<NoiseGeneratorSettings> settings) {
            var server = helper.getLevel().getServer();
            RegistryAccess registries = server.registryAccess();
            LevelStem stem =
                    registries.lookupOrThrow(Registries.LEVEL_STEM).getValue(LevelStem.OVERWORLD);
            NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(biomes, settings);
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

        /**
         * The city as vanilla builds it for {@code seed}: the rotation first, then the pieces on
         * the lowest ocean-floor corner of the placement box.
         */
        Layout layout(ChunkPos chunk, long seed) {
            var context = context(chunk, seed);
            Rotation rotation = Rotation.getRandom(context.random());
            int floor = boxFloor(chunk, rotation, Heightmap.Types.OCEAN_FLOOR_WG);
            List<StructurePiece> pieces = new ArrayList<>();
            EndCityPieces.startHouseTower(
                    templates,
                    new BlockPos(
                            chunk.getBlockX(START_OFFSET_IN_CHUNK),
                            floor,
                            chunk.getBlockZ(START_OFFSET_IN_CHUNK)),
                    rotation,
                    pieces,
                    context.random());
            return new Layout(
                    floor < boxFloor(chunk, rotation, Heightmap.Types.WORLD_SURFACE_WG),
                    floor,
                    pieces);
        }

        boolean isShip(StructurePiece piece) {
            StructureTemplate ship = templates.getOrCreate(SHIP);
            return piece instanceof TemplateStructurePiece template && template.template() == ship;
        }
    }

    /** A city's pieces as vanilla builds them, and whether water covers its floor. */
    record Layout(boolean wet, int floor, List<StructurePiece> pieces) {
        /** The highest y of any piece but the ship, which is moved to the surface. */
        int tallestBuildingY(World world) {
            int top = floor;
            for (StructurePiece piece : pieces) {
                if (world.isShip(piece)) continue;
                top = Math.max(top, piece.getBoundingBox().maxY());
            }
            return top;
        }

        Optional<StructurePiece> ship(World world) {
            return pieces.stream().filter(world::isShip).findFirst();
        }
    }

    private static Holder<Biome> biome(GameTestHelper helper, ResourceKey<Biome> key) {
        return helper.getLevel()
                .getServer()
                .registryAccess()
                .lookupOrThrow(Registries.BIOME)
                .getOrThrow(key);
    }

    /** The probed start chunks, nearest the origin first. */
    static List<ChunkPos> probes() {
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

    static List<StructurePiece> pieces(Structure.GenerationStub stub) {
        return stub.getPiecesBuilder().build().pieces();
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
                if (!world.isShip(piece)) continue;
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

    /** The vanilla End city with the settings of the ocean city. */
    private static EndCityStructure vanilla(World world) {
        return new EndCityStructure(
                new Structure.StructureSettings(
                        world.city().biomes(),
                        world.city().spawnOverrides(),
                        world.city().step(),
                        world.city().terrainAdaptation()));
    }

    /** Whether the ocean city accepted the start exactly as vanilla did, with the same pieces. */
    private static void assertVanillasStart(
            GameTestHelper helper, World world, ChunkPos chunk, long seed, String what) {
        Optional<Structure.GenerationStub> expected =
                vanilla(world).findValidGenerationPoint(world.context(chunk, seed));
        Optional<Structure.GenerationStub> actual =
                world.city().findValidGenerationPoint(world.context(chunk, seed));
        helper.assertTrue(
                expected.isPresent() == actual.isPresent(),
                what + " at " + chunk + " must be accepted exactly where vanilla accepts it");
        if (expected.isEmpty()) return;
        helper.assertValueEqual(
                actual.get().position(), expected.get().position(), what + " " + chunk);
        List<StructurePiece> want = pieces(expected.get());
        List<StructurePiece> got = pieces(actual.get());
        helper.assertValueEqual(got.size(), want.size(), "piece count of " + what + " " + chunk);
        for (int i = 0; i < want.size(); i++) {
            helper.assertValueEqual(
                    got.get(i).getBoundingBox().toString(),
                    want.get(i).getBoundingBox().toString(),
                    "piece " + i + " of " + what + " " + chunk);
        }
    }

    /**
     * A start whose box has no water over it is a vanilla End city: the same position and the same
     * pieces.
     */
    public static void landEndCitiesAreVanillas(GameTestHelper helper) {
        World world = World.of(helper);
        int landStarts = 0;
        for (ChunkPos chunk : probes()) {
            if (landStarts >= MIN_STARTS) break;
            if (world.boxFloors(chunk, Heightmap.Types.OCEAN_FLOOR_WG).stream()
                    .anyMatch(floor -> floor < world.seaLevel())) {
                continue;
            }
            assertVanillasStart(helper, world, chunk, SEED, "land start");
            if (vanilla(world).findValidGenerationPoint(world.context(chunk)).isPresent()) {
                landStarts++;
            }
        }
        helper.assertTrue(
                landStarts >= MIN_STARTS, "the probes held " + landStarts + " land starts");
        helper.succeed();
    }

    /**
     * Blocks of water over a flat floor that no ship floats over: the floor's top block lies one
     * under the keel, which is {@link #SHIP_DRAFT} blocks under the topmost water block.
     */
    private static final int SHALLOW_WATER = SHIP_DRAFT + 1;

    /** Water over a flat floor that holds a ship and most of the city's height over the water. */
    private static final int DEEP_ENOUGH_WATER = 8;

    /** Structure seeds tried on the start chunk of a flat sea, each with its own city. */
    private static final int FLAT_SEEDS = 96;

    private static final ChunkPos FLAT_CHUNK = new ChunkPos(0, 0);

    private static int flatSeaSurfaceY(World world) {
        return world.seaLevel() - 1;
    }

    /**
     * A city over water too shallow for its ship to float stands on that floor without its ship, or
     * is refused: never with the ship at the height of its bridge above the water. Cities without a
     * ship stand there as before.
     */
    public static void citiesOverAShelfTooShallowForTheirShipAreRefused(GameTestHelper helper) {
        World world =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.OCEAN)),
                        SHALLOW_WATER,
                        Blocks.WATER.defaultBlockState());
        int x = FLAT_CHUNK.getBlockX(START_OFFSET_IN_CHUNK);
        int z = FLAT_CHUNK.getBlockZ(START_OFFSET_IN_CHUNK);
        helper.assertValueEqual(
                world.heightAt(Heightmap.Types.OCEAN_FLOOR_WG, x, z),
                flatSeaSurfaceY(world) - SHALLOW_WATER,
                "the y of the shelf's top block");
        int refusedShips = 0;
        int shiplessCities = 0;
        for (long seed = 0; seed < FLAT_SEEDS; seed++) {
            Layout layout = world.layout(FLAT_CHUNK, seed);
            helper.assertTrue(layout.wet(), "the shelf must have water over its floor");
            boolean hasShip = layout.ship(world).isPresent();
            Optional<Structure.GenerationStub> stub =
                    world.city().findValidGenerationPoint(world.context(FLAT_CHUNK, seed));
            helper.assertTrue(
                    !hasShip || stub.isEmpty(),
                    "the city with structure seed "
                            + seed
                            + " has a ship the shelf cannot float and must be refused, but it"
                            + " was accepted with its ship at y="
                            + stub.map(
                                            start ->
                                                    pieces(start).stream()
                                                            .filter(world::isShip)
                                                            .map(
                                                                    piece ->
                                                                            piece.getBoundingBox()
                                                                                    .minY())
                                                            .toList())
                                    .orElse(List.of()));
            if (hasShip) {
                refusedShips++;
            } else if (stub.isPresent()) {
                shiplessCities++;
            }
        }
        helper.assertTrue(
                refusedShips >= MIN_STARTS && shiplessCities >= MIN_STARTS,
                "the seeds held "
                        + refusedShips
                        + " cities with a ship and "
                        + shiplessCities
                        + " accepted cities without one");
        helper.succeed();
    }

    /**
     * Water is what makes a sea: a flat sea of lava, which the heightmaps cannot tell from water,
     * gets vanilla's city standing on its surface, with no floor lowering and no floating ship.
     */
    public static void citiesOverALavaSeaAreVanillas(GameTestHelper helper) {
        World world =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.OCEAN)),
                        DEEP_ENOUGH_WATER,
                        Blocks.LAVA.defaultBlockState());
        int x = FLAT_CHUNK.getBlockX(START_OFFSET_IN_CHUNK);
        int z = FLAT_CHUNK.getBlockZ(START_OFFSET_IN_CHUNK);
        helper.assertTrue(
                world.heightAt(Heightmap.Types.OCEAN_FLOOR_WG, x, z)
                        < world.heightAt(Heightmap.Types.WORLD_SURFACE_WG, x, z),
                "the lava must stand over the floor");
        helper.assertTrue(
                world.generator()
                        .getBaseColumn(x, z, world.height(), world.randomState())
                        .getBlock(flatSeaSurfaceY(world))
                        .is(Blocks.LAVA),
                "the top of the sea must be lava");
        for (long seed = 0; seed < SEEDS_PER_LAVA_CHUNK; seed++) {
            assertVanillasStart(helper, world, FLAT_CHUNK, seed, "lava sea start");
        }
        helper.succeed();
    }

    private static final int SEEDS_PER_LAVA_CHUNK = 24;

    /**
     * Vanilla's frozen ocean builds icebergs of packed ice into its water and over it, from the
     * surface rule ({@code MaterialSystem.java:193-194,305-320}), and its iceberg feature before
     * the city is placed ({@code IcebergFeature}, {@code BiomeDefaultFeatures.java:407-409}). A
     * ship template overwrites what is in its box, so a hull moored there would stand cut into ice.
     * The same cities that float in an ocean have no ship in a frozen ocean, where no mooring is
     * free of ice, and stand on the floor without it.
     */
    public static void citiesInAFrozenOceanHaveNoShipInTheIce(GameTestHelper helper) {
        World ocean =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.OCEAN)),
                        DEEP_ENOUGH_WATER,
                        Blocks.WATER.defaultBlockState());
        World frozen =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.FROZEN_OCEAN)),
                        DEEP_ENOUGH_WATER,
                        Blocks.WATER.defaultBlockState());
        int afloat = 0;
        int refusedInIce = 0;
        int shiplessInIce = 0;
        for (long seed = 0; seed < FLAT_SEEDS; seed++) {
            boolean hasShip = ocean.layout(FLAT_CHUNK, seed).ship(ocean).isPresent();
            Optional<Structure.GenerationStub> inOcean =
                    ocean.city().findValidGenerationPoint(ocean.context(FLAT_CHUNK, seed));
            Optional<Structure.GenerationStub> inIce =
                    frozen.city().findValidGenerationPoint(frozen.context(FLAT_CHUNK, seed));
            if (hasShip) {
                helper.assertTrue(
                        inOcean.isPresent(),
                        "the city with a ship and structure seed " + seed + " floats in an ocean");
                afloat++;
                helper.assertTrue(
                        inIce.isEmpty(),
                        "the city with a ship and structure seed "
                                + seed
                                + " must be refused in a frozen ocean, where the ship cannot be"
                                + " moored clear of the ice");
                refusedInIce++;
            } else if (inIce.isPresent()) {
                shiplessInIce++;
            }
        }
        helper.assertTrue(
                afloat >= MIN_STARTS && refusedInIce >= MIN_STARTS && shiplessInIce >= MIN_STARTS,
                "the seeds held "
                        + afloat
                        + " ships afloat, "
                        + refusedInIce
                        + " refused in the ice and "
                        + shiplessInIce
                        + " cities without a ship in it");
        helper.succeed();
    }

    /**
     * A block x of the flat sea: west of it is frozen ocean, east of it ocean (a quart multiple).
     */
    private static final int FROZEN_BEFORE_X = 8;

    /**
     * A ship moored in water whose frozen ocean lies to one side keeps an iceberg's reach from it,
     * because icebergs start in the frozen ocean and reach {@link #ICEBERG_REACH} blocks. The ships
     * that would lie closer in their generated place move east, or their city is refused.
     */
    public static void shipsKeepAnIcebergReachFromAFrozenOcean(GameTestHelper helper) {
        World world =
                World.flat(
                        helper,
                        new FrozenWestBiomeSource(
                                biome(helper, Biomes.FROZEN_OCEAN),
                                biome(helper, Biomes.OCEAN),
                                QuartPos.fromBlock(FROZEN_BEFORE_X)),
                        DEEP_ENOUGH_WATER,
                        Blocks.WATER.defaultBlockState());
        int clearOfTheIce = FROZEN_BEFORE_X + ICEBERG_REACH;
        int moored = 0;
        int moved = 0;
        for (long seed = 0; seed < FLAT_SEEDS; seed++) {
            Optional<Structure.GenerationStub> stub =
                    world.city().findValidGenerationPoint(world.context(FLAT_CHUNK, seed));
            if (stub.isEmpty()) continue;
            Optional<StructurePiece> ship =
                    pieces(stub.get()).stream().filter(world::isShip).findFirst();
            if (ship.isEmpty()) continue;
            moored++;
            helper.assertTrue(
                    ship.get().getBoundingBox().minX() >= clearOfTheIce,
                    "the ship of the city with structure seed "
                            + seed
                            + " lies at x "
                            + ship.get().getBoundingBox().minX()
                            + ", within "
                            + ICEBERG_REACH
                            + " blocks of the frozen ocean that ends at x "
                            + FROZEN_BEFORE_X);
            if (world.layout(FLAT_CHUNK, seed).ship(world).orElseThrow().getBoundingBox().minX()
                    < clearOfTheIce) {
                moved++;
            }
        }
        helper.assertTrue(
                moved >= 1,
                "the seeds held " + moored + " moored ships, " + moved + " of them moved");
        helper.succeed();
    }

    /** Frozen ocean west of a block x, ocean east of it. */
    private static final class FrozenWestBiomeSource extends BiomeSource implements BiomeResolver {
        private final Holder<Biome> frozen;
        private final Holder<Biome> ocean;
        private final int firstOceanQuartX;

        FrozenWestBiomeSource(Holder<Biome> frozen, Holder<Biome> ocean, int firstOceanQuartX) {
            this.frozen = frozen;
            this.ocean = ocean;
            this.firstOceanQuartX = firstOceanQuartX;
        }

        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            return FixedBiomeSource.CODEC;
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return Stream.of(frozen, ocean);
        }

        @Override
        public BiomeResolver createResolver(Climate.Sampler sampler) {
            return this;
        }

        @Override
        public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
            return quartX < firstOceanQuartX ? frozen : ocean;
        }
    }
}
