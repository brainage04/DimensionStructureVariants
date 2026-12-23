package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.gametest.ServerGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.IntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.TilingMode;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.structures.EndCityStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public final class EndCityAtSeaGameTests {
    private static final ResourceKey<Structure> CITY =
            ResourceKey.create(
                    Registries.STRUCTURE, DimensionStructureVariants.of("end_city_overworld"));

    static final Identifier SHIP = Identifier.withDefaultNamespace("end_city/ship");

    private static final long SEED = 20261129L;

    /** Chunks between probed start chunks, and how many rings of them a search may walk. */
    private static final int PROBE_STEP = 3;

    private static final int MAX_PROBE_RINGS = 60;

    /** Starts a test needs to see of each kind before it can judge the structure. */
    static final int MIN_STARTS = 3;

    static final int SHIP_DRAFT = EndShipMooring.SHIP_DRAFT;

    /** Vanilla's five-by-five placement box: a corner offset of 5 on each rotation's two axes. */
    private static final int BOX_OFFSET = 5;

    /** The start's x and z inside its chunk (vanilla's {@code START_OFFSET_IN_CHUNK}). */
    static final int START_OFFSET_IN_CHUNK = 7;

    private EndCityAtSeaGameTests() {}

    record World(
            RegistryAccess registries,
            NoiseBasedChunkGenerator generator,
            RandomState randomState,
            LevelHeightAccessor height,
            StructureTemplateManager templates,
            Structure city) {
        /** The real Overworld terrain of {@link #SEED}, under a biome source of the ocean only. */
        static World of(final GameTestHelper helper) {
            final RegistryAccess registries = helper.getLevel().getServer().registryAccess();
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
        static World flat(
                final GameTestHelper helper,
                final BiomeSource biomes,
                final int waterDepth,
                final BlockState fluid) {
            return flat(helper, biomes, fluid, seaLevel -> solidUpTo(seaLevel - 1 - waterDepth));
        }

        /**
         * A flat floor {@code shallowWater} blocks under the sea's top, which is {@code deepWater}
         * blocks under it beyond the plane at {@code edge} on {@code axis}, on the side of the
         * higher coordinates when {@code higherSide} and on the other side otherwise.
         */
        static World flatWithDeepSide(
                final GameTestHelper helper,
                final BiomeSource biomes,
                final int shallowWater,
                final int deepWater,
                final Direction.Axis axis,
                final int edge,
                final boolean higherSide) {
            return flat(
                    helper,
                    biomes,
                    Blocks.WATER.defaultBlockState(),
                    seaLevel ->
                            DensityFunctions.lerp(
                                    DensityFunctions.gradient(
                                            axis,
                                            TilingMode.CLAMP_TO_EDGE,
                                            edge,
                                            higherSide ? edge + 1 : edge - 1,
                                            0.0F,
                                            1.0F),
                                    solidUpTo(seaLevel - 1 - shallowWater),
                                    solidUpTo(seaLevel - 1 - deepWater)));
        }

        private static DensityFunction solidUpTo(final int topSolidY) {
            return DensityFunctions.yClampedGradient(topSolidY, topSolidY + 1, 1.0F, -1.0F);
        }

        // deprecated-api: the settings record has no copy method, so a component is read to pass on
        @SuppressWarnings("deprecation")
        private static World flat(
                final GameTestHelper helper,
                final BiomeSource biomes,
                final BlockState fluid,
                final IntFunction<DensityFunction> finalDensity) {
            final NoiseGeneratorSettings overworld =
                    helper.getLevel()
                            .getServer()
                            .registryAccess()
                            .lookupOrThrow(Registries.NOISE_SETTINGS)
                            .getOrThrow(NoiseGeneratorSettings.OVERWORLD)
                            .value();
            final NoiseRouter router = overworld.noiseRouter();
            final NoiseGeneratorSettings flat =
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
                                    finalDensity.apply(overworld.seaLevel())),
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
                final GameTestHelper helper,
                final BiomeSource biomes,
                final Holder<NoiseGeneratorSettings> settings) {
            final var server = helper.getLevel().getServer();
            final RegistryAccess registries = server.registryAccess();
            final LevelStem stem =
                    registries.lookupOrThrow(Registries.LEVEL_STEM).getValue(LevelStem.OVERWORLD);
            final NoiseBasedChunkGenerator generator =
                    new NoiseBasedChunkGenerator(biomes, settings);
            final RandomState randomState =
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

        Structure.GenerationContext context(final ChunkPos chunk) {
            return this.context(chunk, SEED);
        }

        Structure.GenerationContext context(final ChunkPos chunk, final long structureSeed) {
            return new Structure.GenerationContext(
                    this.registries,
                    this.generator,
                    this.generator.getBiomeSource(),
                    this.randomState.createClimateSampler(
                            SamplerContext.builder().enableCaches().build()),
                    this.randomState,
                    this.templates,
                    structureSeed,
                    chunk,
                    this.height,
                    biome -> true);
        }

        int seaLevel() {
            return this.generator.getSeaLevel();
        }

        int heightAt(final Heightmap.Types heightmap, final int x, final int z) {
            return this.generator.getFirstOccupiedHeight(
                    x, z, heightmap, this.height, this.randomState);
        }

        /** The lowest of the box's four corners, as vanilla offsets them for {@code rotation}. */
        int boxFloor(
                final ChunkPos chunk, final Rotation rotation, final Heightmap.Types heightmap) {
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
            final int x = chunk.getBlockX(START_OFFSET_IN_CHUNK);
            final int z = chunk.getBlockZ(START_OFFSET_IN_CHUNK);
            return Math.min(
                    Math.min(this.heightAt(heightmap, x, z), this.heightAt(heightmap, x, z + dz)),
                    Math.min(
                            this.heightAt(heightmap, x + dx, z),
                            this.heightAt(heightmap, x + dx, z + dz)));
        }

        /** The lowest of vanilla's four box corners, for each of the four rotations. */
        List<Integer> boxFloors(final ChunkPos chunk, final Heightmap.Types heightmap) {
            final int x = chunk.getBlockX(START_OFFSET_IN_CHUNK);
            final int z = chunk.getBlockZ(START_OFFSET_IN_CHUNK);
            final List<Integer> floors = new ArrayList<>();
            for (int dx : new int[] {BOX_OFFSET, -BOX_OFFSET}) {
                for (int dz : new int[] {BOX_OFFSET, -BOX_OFFSET}) {
                    floors.add(
                            Math.min(
                                    Math.min(
                                            this.heightAt(heightmap, x, z),
                                            this.heightAt(heightmap, x, z + dz)),
                                    Math.min(
                                            this.heightAt(heightmap, x + dx, z),
                                            this.heightAt(heightmap, x + dx, z + dz))));
                }
            }
            return floors;
        }

        /**
         * The city as vanilla builds it for {@code seed}: the rotation first, then the pieces on
         * the lowest ocean-floor corner of the placement box.
         */
        Layout layout(final ChunkPos chunk, final long seed) {
            final var context = this.context(chunk, seed);
            final Rotation rotation = Rotation.getRandom(context.random());
            final int floor = this.boxFloor(chunk, rotation, Heightmap.Types.OCEAN_FLOOR_WG);
            final List<StructurePiece> pieces = new ArrayList<>();
            EndCityPieces.startHouseTower(
                    this.templates,
                    new BlockPos(
                            chunk.getBlockX(START_OFFSET_IN_CHUNK),
                            floor,
                            chunk.getBlockZ(START_OFFSET_IN_CHUNK)),
                    rotation,
                    pieces,
                    context.random());
            return new Layout(
                    floor < this.boxFloor(chunk, rotation, Heightmap.Types.WORLD_SURFACE_WG),
                    floor,
                    pieces);
        }

        boolean isShip(final StructurePiece piece) {
            final StructureTemplate ship = this.templates.getOrCreate(SHIP);
            return piece instanceof TemplateStructurePiece template && template.template() == ship;
        }
    }

    /** A city's pieces as vanilla builds them, and whether water covers its floor. */
    record Layout(boolean wet, int floor, List<StructurePiece> pieces) {
        Optional<StructurePiece> ship(final World world) {
            return this.pieces.stream().filter(world::isShip).findFirst();
        }
    }

    static Holder<Biome> biome(final GameTestHelper helper, final ResourceKey<Biome> key) {
        return helper.getLevel()
                .getServer()
                .registryAccess()
                .lookupOrThrow(Registries.BIOME)
                .getOrThrow(key);
    }

    /** The probed start chunks, nearest the origin first. */
    static List<ChunkPos> probes() {
        final List<ChunkPos> chunks = new ArrayList<>();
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

    static List<StructurePiece> pieces(final Structure.GenerationStub stub) {
        return stub.getPiecesBuilder().build().pieces();
    }

    private static final ChunkPos REAL_TERRAIN_SHIP_CHUNK = new ChunkPos(-24, -33);

    @ServerGameTest(maxTicks = 400)
    public static void oceanCitiesOnRealTerrainKeepTheirShipAndAlignment(
            final GameTestHelper helper) {
        final World world = World.of(helper);
        final List<ChunkPos> chunks = probes();
        chunks.addFirst(REAL_TERRAIN_SHIP_CHUNK);
        int oceanStarts = 0;
        int ships = 0;
        for (ChunkPos chunk : chunks) {
            if (oceanStarts >= MIN_STARTS && ships > 0) {
                break;
            }
            final Layout layout = world.layout(chunk, SEED);
            final boolean pinnedShip = chunk.equals(REAL_TERRAIN_SHIP_CHUNK);
            if (pinnedShip) {
                helper.assertTrue(
                        layout.wet() && layout.ship(world).isPresent(),
                        "the fixed real-terrain fixture must remain an ocean city with a ship");
            }
            if (!layout.wet()) {
                continue;
            }
            final Optional<Structure.GenerationStub> stub =
                    world.city().findValidGenerationPoint(world.context(chunk));
            helper.assertTrue(
                    !pinnedShip || stub.isPresent(),
                    "the fixed sloped-ocean fixture must keep its aligned floating ship");
            if (stub.isEmpty()) {
                continue;
            }
            assertAligned(helper, world, layout, stub.get(), "real terrain " + chunk);
            oceanStarts++;
            if (layout.ship(world).isPresent()) {
                ships++;
            }
            System.out.println(
                    "DSV real-terrain regression: seed="
                            + SEED
                            + " chunk="
                            + chunk
                            + " hasShip="
                            + layout.ship(world).isPresent());
        }
        helper.assertTrue(
                oceanStarts >= MIN_STARTS && ships > 0,
                "real Overworld terrain must accept at least "
                        + MIN_STARTS
                        + " ocean cities, including an aligned floating ship");
        helper.succeed();
    }

    @ServerGameTest(maxTicks = 400)
    public static void oceanCitiesKeepTheirVanillaAlignmentAndFloatTheirShip(
            final GameTestHelper helper) {
        final World world =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.OCEAN)),
                        DEEP_ENOUGH_WATER,
                        Blocks.WATER.defaultBlockState());
        int ships = 0;
        int shipless = 0;
        for (long seed = 0;
                seed < FLAT_SEEDS && (ships < MIN_STARTS || shipless < MIN_STARTS);
                seed++) {
            final Layout layout = world.layout(FLAT_CHUNK, seed);
            helper.assertTrue(
                    layout.pieces().stream().filter(world::isShip).count() <= 1,
                    "vanilla generates at most one ship per city");
            final Optional<Structure.GenerationStub> stub =
                    world.city().findValidGenerationPoint(world.context(FLAT_CHUNK, seed));
            if (stub.isEmpty()) {
                continue;
            }
            assertAligned(helper, world, layout, stub.get(), "structure seed " + seed);
            if (layout.ship(world).isPresent()) {
                if (ships++ == 0) {
                    System.out.println(
                            "DSV aligned-city screenshot: structureSeed="
                                    + seed
                                    + " chunk="
                                    + FLAT_CHUNK
                                    + " waterDepth="
                                    + DEEP_ENOUGH_WATER
                                    + " waterSurfaceY="
                                    + flatSeaSurfaceY(world)
                                    + " origin="
                                    + stub.get().position()
                                    + " ship="
                                    + pieces(stub.get()).stream()
                                            .filter(world::isShip)
                                            .findFirst()
                                            .orElseThrow()
                                            .getBoundingBox()
                                    + " cityBounds="
                                    + BoundingBox.encapsulatingBoxes(
                                                    pieces(stub.get()).stream()
                                                            .map(StructurePiece::getBoundingBox)
                                                            .toList())
                                            .orElseThrow());
                }
            } else {
                shipless++;
            }
        }
        helper.assertTrue(
                ships >= MIN_STARTS && shipless >= MIN_STARTS,
                "the fixtures must include aligned ships and unchanged shipless cities");
        helper.succeed();
    }

    private static void assertAligned(
            final GameTestHelper helper,
            final World world,
            final Layout vanilla,
            final Structure.GenerationStub actual,
            final String what) {
        final int dy =
                vanilla.ship(world)
                        .map(
                                ship ->
                                        flatSeaSurfaceY(world)
                                                - SHIP_DRAFT
                                                - ship.getBoundingBox().minY())
                        .orElse(0);
        helper.assertValueEqual(
                actual.position().getY(), vanilla.floor() + dy, what + " generation origin");
        final List<StructurePiece> got = pieces(actual);
        helper.assertValueEqual(got.size(), vanilla.pieces().size(), what + " piece count");
        for (int i = 0; i < got.size(); i++) {
            final StructurePiece expected = vanilla.pieces().get(i);
            helper.assertValueEqual(
                    got.get(i).getBoundingBox().toString(),
                    expected.getBoundingBox().moved(0, dy, 0).toString(),
                    what + " piece " + i + " preserves its vanilla offset from the ship and gate");
            helper.assertValueEqual(
                    ((TemplateStructurePiece) got.get(i)).templatePosition(),
                    ((TemplateStructurePiece) expected).templatePosition().offset(0, dy, 0),
                    what + " piece " + i + " moves its saved template origin too");
        }
    }

    /** The vanilla End city with the settings of the ocean city. */
    private static EndCityStructure vanilla(final World world) {
        return new EndCityStructure(
                new Structure.StructureSettings(
                        world.city().biomes(),
                        world.city().spawnOverrides(),
                        world.city().step(),
                        world.city().terrainAdaptation()));
    }

    /** Whether the ocean city accepted the start exactly as vanilla did, with the same pieces. */
    private static void assertVanillasStart(
            final GameTestHelper helper,
            final World world,
            final ChunkPos chunk,
            final long seed,
            final String what) {
        final Optional<Structure.GenerationStub> expected =
                vanilla(world).findValidGenerationPoint(world.context(chunk, seed));
        final Optional<Structure.GenerationStub> actual =
                world.city().findValidGenerationPoint(world.context(chunk, seed));
        helper.assertTrue(
                expected.isPresent() == actual.isPresent(),
                what + " at " + chunk + " must be accepted exactly where vanilla accepts it");
        if (expected.isEmpty()) {
            return;
        }
        helper.assertValueEqual(
                actual.get().position(), expected.get().position(), what + " " + chunk);
        final List<StructurePiece> want = pieces(expected.get());
        final List<StructurePiece> got = pieces(actual.get());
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
    @ServerGameTest(maxTicks = 400)
    public static void landEndCitiesAreVanillas(final GameTestHelper helper) {
        final World world = World.of(helper);
        int landStarts = 0;
        for (ChunkPos chunk : probes()) {
            if (landStarts >= MIN_STARTS) {
                break;
            }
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

    static final int DEEP_ENOUGH_WATER = 96;

    /** Structure seeds tried on the start chunk of a flat sea, each with its own city. */
    static final int FLAT_SEEDS = 96;

    static final ChunkPos FLAT_CHUNK = new ChunkPos(0, 0);

    static int flatSeaSurfaceY(final World world) {
        return world.seaLevel() - 1;
    }

    /**
     * A city over water too shallow for its ship to float stands on that floor without its ship, or
     * is refused: never with the ship at the height of its bridge above the water. Cities without a
     * ship stand there as before.
     */
    @ServerGameTest(maxTicks = 400)
    public static void citiesOverAShelfTooShallowForTheirShipAreRefused(
            final GameTestHelper helper) {
        final World world =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.OCEAN)),
                        SHALLOW_WATER,
                        Blocks.WATER.defaultBlockState());
        final int x = FLAT_CHUNK.getBlockX(START_OFFSET_IN_CHUNK);
        final int z = FLAT_CHUNK.getBlockZ(START_OFFSET_IN_CHUNK);
        helper.assertValueEqual(
                world.heightAt(Heightmap.Types.OCEAN_FLOOR_WG, x, z),
                flatSeaSurfaceY(world) - SHALLOW_WATER,
                "the y of the shelf's top block");
        int refusedShips = 0;
        int shiplessCities = 0;
        for (long seed = 0;
                seed < FLAT_SEEDS && (refusedShips < MIN_STARTS || shiplessCities < MIN_STARTS);
                seed++) {
            final Layout layout = world.layout(FLAT_CHUNK, seed);
            helper.assertTrue(layout.wet(), "the shelf must have water over its floor");
            final boolean hasShip = layout.ship(world).isPresent();
            final Optional<Structure.GenerationStub> stub =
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
    @ServerGameTest(maxTicks = 400)
    public static void citiesOverALavaSeaAreVanillas(final GameTestHelper helper) {
        final World world =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.OCEAN)),
                        DEEP_ENOUGH_WATER,
                        Blocks.LAVA.defaultBlockState());
        final int x = FLAT_CHUNK.getBlockX(START_OFFSET_IN_CHUNK);
        final int z = FLAT_CHUNK.getBlockZ(START_OFFSET_IN_CHUNK);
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
     * A frozen ocean keeps no city's ship out: the cities that float in an ocean float in a frozen
     * ocean too, at the same place, because the ice is kept out of the ship's box instead (see
     * {@code EndShipIceGameTests}).
     */
    @ServerGameTest(maxTicks = 400)
    public static void citiesInAFrozenOceanKeepTheirShip(final GameTestHelper helper) {
        final World ocean =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.OCEAN)),
                        DEEP_ENOUGH_WATER,
                        Blocks.WATER.defaultBlockState());
        final World frozen =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.FROZEN_OCEAN)),
                        DEEP_ENOUGH_WATER,
                        Blocks.WATER.defaultBlockState());
        int afloat = 0;
        for (long seed = 0; seed < FLAT_SEEDS && afloat < MIN_STARTS; seed++) {
            final Optional<Structure.GenerationStub> inOcean =
                    ocean.city().findValidGenerationPoint(ocean.context(FLAT_CHUNK, seed));
            final Optional<Structure.GenerationStub> inIce =
                    frozen.city().findValidGenerationPoint(frozen.context(FLAT_CHUNK, seed));
            helper.assertTrue(
                    inOcean.isPresent() == inIce.isPresent(),
                    "the city with structure seed "
                            + seed
                            + " must be generated in a frozen ocean exactly where it is in an ocean");
            if (inIce.isEmpty()) {
                continue;
            }
            final Optional<StructurePiece> ship =
                    pieces(inIce.get()).stream().filter(frozen::isShip).findFirst();
            if (ship.isEmpty()) {
                continue;
            }
            helper.assertValueEqual(
                    ship.get().getBoundingBox().minY(),
                    flatSeaSurfaceY(frozen) - SHIP_DRAFT,
                    "the keel of the frozen ocean ship with structure seed " + seed);
            afloat++;
        }
        helper.assertTrue(afloat >= MIN_STARTS, "the seeds held " + afloat + " ships afloat");
        helper.succeed();
    }

    @ServerGameTest(maxTicks = 400)
    public static void citiesInDeepWaterRespectTheirFullHeight(final GameTestHelper helper) {
        final World world =
                World.flat(
                        helper,
                        new FixedBiomeSource(biome(helper, Biomes.OCEAN)),
                        DEEP_OCEAN_WATER,
                        Blocks.WATER.defaultBlockState());
        int acceptedShips = 0;
        int buriedCities = 0;
        for (long seed = 0;
                seed < FLAT_SEEDS && (acceptedShips < MIN_STARTS || buriedCities < MIN_STARTS);
                seed++) {
            final Layout layout = world.layout(FLAT_CHUNK, seed);
            final Optional<StructurePiece> ship = layout.ship(world);
            if (ship.isEmpty()) {
                continue;
            }
            final int dy = flatSeaSurfaceY(world) - SHIP_DRAFT - ship.get().getBoundingBox().minY();
            final boolean buried =
                    layout.pieces().stream()
                            .anyMatch(piece -> piece.getBoundingBox().minY() + dy < layout.floor());
            final Optional<Structure.GenerationStub> stub =
                    world.city().findValidGenerationPoint(world.context(FLAT_CHUNK, seed));
            if (buried) {
                helper.assertTrue(
                        stub.isEmpty(), "seed " + seed + " would bury the aligned city's base");
                if (buriedCities++ == 0) {
                    System.out.println(
                            "DSV refused-city screenshot: structureSeed="
                                    + seed
                                    + " chunk="
                                    + FLAT_CHUNK
                                    + " waterDepth="
                                    + DEEP_OCEAN_WATER
                                    + " floorY="
                                    + layout.floor()
                                    + " requiredShiftY="
                                    + dy);
                }
            } else if (stub.isPresent()) {
                assertAligned(helper, world, layout, stub.get(), "deep-water seed " + seed);
                acceptedShips++;
            }
        }
        helper.assertTrue(
                acceptedShips >= MIN_STARTS && buriedCities >= MIN_STARTS,
                "the fixtures must include cities that fit and cities taller than the water depth");
        helper.succeed();
    }

    private static final int DEEP_OCEAN_WATER = 40;

    @ServerGameTest(maxTicks = 400)
    public static void unfitAlignedCitiesAreRefusedWithoutMovingAnyPiece(
            final GameTestHelper helper) {
        final BiomeSource ocean = new FixedBiomeSource(biome(helper, Biomes.OCEAN));
        final World world =
                World.flat(helper, ocean, DEEP_ENOUGH_WATER, Blocks.WATER.defaultBlockState());
        for (long seed = 0; seed < FLAT_SEEDS; seed++) {
            final Layout layout = world.layout(FLAT_CHUNK, seed);
            final Optional<StructurePiece> ship = layout.ship(world);
            if (ship.isEmpty()) {
                continue;
            }
            if (world.city().findValidGenerationPoint(world.context(FLAT_CHUNK, seed)).isEmpty()) {
                continue;
            }
            final int dy = flatSeaSurfaceY(world) - SHIP_DRAFT - ship.get().getBoundingBox().minY();
            final int bottom =
                    layout.pieces().stream()
                            .mapToInt(piece -> piece.getBoundingBox().minY() + dy)
                            .min()
                            .orElseThrow();
            final int top =
                    layout.pieces().stream()
                            .mapToInt(piece -> piece.getBoundingBox().maxY() + dy)
                            .max()
                            .orElseThrow();
            final World lowCeiling =
                    new World(
                            world.registries(),
                            world.generator(),
                            world.randomState(),
                            LevelHeightAccessor.create(
                                    world.height().getMinY(), top - world.height().getMinY()),
                            world.templates(),
                            world.city());
            assertRefusedUnchanged(helper, lowCeiling, layout, "city above build height");
            final World highBottom =
                    new World(
                            world.registries(),
                            world.generator(),
                            world.randomState(),
                            LevelHeightAccessor.create(
                                    bottom + 1, world.height().getMaxY() - bottom),
                            world.templates(),
                            world.city());
            assertRefusedUnchanged(helper, highBottom, layout, "city below build height");
            final World lava =
                    World.flat(helper, ocean, DEEP_ENOUGH_WATER, Blocks.LAVA.defaultBlockState());
            assertRefusedUnchanged(helper, lava, layout, "ship without water at its surface");
            final World slope =
                    World.flatWithDeepSide(
                            helper,
                            ocean,
                            SHALLOW_WATER,
                            DEEP_ENOUGH_WATER,
                            Direction.Axis.X,
                            layout.pieces().getFirst().getBoundingBox().maxX() + 1,
                            true);
            assertRefusedUnchanged(helper, slope, layout, "terrain intersects submerged city");
            final TemplateStructurePiece originalShip = (TemplateStructurePiece) ship.get();
            layout.pieces()
                    .add(
                            new EndCityPieces.EndCityPiece(
                                    world.templates(),
                                    "ship",
                                    originalShip.templatePosition().offset(0, 1, 0),
                                    originalShip.getRotation(),
                                    true));
            assertRefusedUnchanged(
                    helper,
                    world,
                    layout,
                    "ships at different heights cannot share one translation");
            layout.pieces().removeLast();

            final int distance = SectionPos.sectionToBlockCoord(ChunkStatus.MAX_STRUCTURE_DISTANCE);
            final int shiftX =
                    FLAT_CHUNK.getMaxBlockX() + distance + 1 - ship.get().getBoundingBox().minX();
            for (StructurePiece piece : layout.pieces()) {
                piece.move(shiftX, 0, 0);
            }
            assertRefusedUnchanged(helper, world, layout, "city outside placement radius");
            helper.succeed();
            return;
        }
        throw new AssertionError("the deep-water fixture must contain an aligned city with a ship");
    }

    private static void assertRefusedUnchanged(
            final GameTestHelper helper,
            final World world,
            final Layout layout,
            final String what) {
        final List<String> boxes =
                layout.pieces().stream().map(piece -> piece.getBoundingBox().toString()).toList();
        final List<BlockPos> origins =
                layout.pieces().stream()
                        .map(piece -> ((TemplateStructurePiece) piece).templatePosition())
                        .toList();
        final OptionalInt shift =
                EndShipMooring.moor(
                        world.context(FLAT_CHUNK), layout.pieces(), flatSeaSurfaceY(world));
        helper.assertTrue(shift.isEmpty(), what + " must refuse the whole city");
        for (int i = 0; i < layout.pieces().size(); i++) {
            helper.assertValueEqual(
                    layout.pieces().get(i).getBoundingBox().toString(),
                    boxes.get(i),
                    what + " must not partially move piece " + i);
            helper.assertValueEqual(
                    ((TemplateStructurePiece) layout.pieces().get(i)).templatePosition(),
                    origins.get(i),
                    what + " must not partially move template " + i);
        }
    }
}
