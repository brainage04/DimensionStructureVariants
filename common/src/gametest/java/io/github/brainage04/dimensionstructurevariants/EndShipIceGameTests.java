package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.gametest.ServerGameTest;
import io.github.brainage04.dimensionstructurevariants.EndCityAtSeaGameTests.World;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.feature.BlueIceFeature;
import net.minecraft.world.level.levelgen.feature.IcebergFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Vanilla's ice features, which run after a structure's pieces are placed or before them in a
 * neighbouring chunk, keep out of the box of an End city's ship, and the ice the surface rule
 * builds is cleared by the ship's own placement.
 *
 * <p>The tests register a ship city of the flat sea as a start of the structure in chunks of the
 * test level far from every other test, run the feature on the test level (a {@code WorldGenLevel})
 * around it, and count ice in the ship's box. The same feature with the same random {@link
 * #CONTROL_OFFSET} blocks away, where no start lies, shows that it fills such a box.
 */
public final class EndShipIceGameTests {
    private static final ChunkPos ICEBERG_CHUNK = new ChunkPos(4000, 4000);
    private static final ChunkPos BLUE_ICE_CHUNK = new ChunkPos(4100, 4000);
    private static final ChunkPos SURFACE_ICE_CHUNK = new ChunkPos(4200, 4000);
    private static final ChunkPos REGION_CHUNK = new ChunkPos(4400, 4000);
    private static final ChunkPos BOUNDARY_CHUNK = new ChunkPos(4700, 4000);
    private static final ChunkPos DRY_CHUNK = new ChunkPos(4800, 4000);
    private static final ChunkPos SAVED_CHUNK = new ChunkPos(4900, 4000);
    private static final ChunkPos RELOAD_CHUNK = new ChunkPos(4500, 4000);
    private static final ChunkPos PIECE_CHUNK = new ChunkPos(4600, 4000);

    /** Blocks between a ship and the place where the same feature runs without one. */
    private static final int CONTROL_OFFSET = 800;

    /** Random seeds of the feature runs: icebergs differ in size and shape with the seed. */
    private static final int FEATURE_SEEDS = 8;

    private static final int SECTION_BLOCKS = 16;

    /** Blocks around the blue ice origin cleared to air, as sea water at the world's bottom. */
    private static final int POCKET_RADIUS = 4;

    private static final int POCKET_HEIGHT = 8;

    /** Chunks around a FEATURES step's centre that the test backs with the level's own chunks. */
    private static final int FEATURE_READ_CHUNKS = 2;

    /** Blocks a dry city's ship is moved down, so its box reaches the sea level of the icebergs. */
    private static final int DRY_SHIP_DROP = 2;

    private EndShipIceGameTests() {}

    /** The ship piece, and the pivot vanilla places every piece of its start around. */
    private record Ship(StructurePiece piece, BlockPos pivot) {
        BoundingBox hull() {
            return this.piece.getBoundingBox();
        }
    }

    private static boolean isIce(final BlockState state) {
        return state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE)
                || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.ICE);
    }

    private static int countIce(final BlockGetter level, final BoundingBox box) {
        int ice = 0;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    if (isIce(level.getBlockState(pos.set(x, y, z)))) {
                        ice++;
                    }
                }
            }
        }
        return ice;
    }

    /** A flat sea whose cities have ships; the ice is placed by the test, whatever the biome. */
    private static World sea(final GameTestHelper helper) {
        return World.flat(
                helper,
                new FixedBiomeSource(EndCityAtSeaGameTests.biome(helper, Biomes.OCEAN)),
                EndCityAtSeaGameTests.DEEP_ENOUGH_WATER,
                Blocks.WATER.defaultBlockState());
    }

    /**
     * The first city with a ship that the flat sea generates at {@code chunk}, registered in the
     * test level as a start of the structure with a reference in every chunk its box touches, as
     * natural generation registers one. The ship is moved up by {@code dy} blocks.
     */
    private static Ship registerShip(
            final GameTestHelper helper,
            final World world,
            final ChunkPos chunk,
            final IShipMove dy) {
        return registerShip(helper, world, chunk, dy, box -> 0);
    }

    /** As above, with the ship also moved east by {@code dx} blocks before its start is made. */
    private static Ship registerShip(
            final GameTestHelper helper,
            final World world,
            final ChunkPos chunk,
            final IShipMove dy,
            final IShipMove dx) {
        return registerShip(helper, world, chunk, dy, dx, box -> 0);
    }

    /** As above, with the ship also moved south by {@code dz} blocks. */
    private static Ship registerShip(
            final GameTestHelper helper,
            final World world,
            final ChunkPos chunk,
            final IShipMove dy,
            final IShipMove dx,
            final IShipMove dz) {
        final ServerLevel level = helper.getLevel();
        for (long seed = 0; seed < EndCityAtSeaGameTests.FLAT_SEEDS; seed++) {
            final Optional<Structure.GenerationStub> stub =
                    world.city().findValidGenerationPoint(world.context(chunk, seed));
            if (stub.isEmpty()) {
                continue;
            }
            final PiecesContainer container = stub.get().getPiecesBuilder().build();
            final Optional<StructurePiece> ship =
                    container.pieces().stream().filter(world::isShip).findFirst();
            if (ship.isEmpty()) {
                continue;
            }
            final BoundingBox before = ship.get().getBoundingBox();
            ship.get().move(dx.by(before), dy.by(before), dz.by(before));
            final BoundingBox first = container.pieces().getFirst().getBoundingBox();
            final BlockPos pivot =
                    new BlockPos(first.getCenter().getX(), first.minY(), first.getCenter().getZ());
            final StructureStart start =
                    new StructureStart(
                            world.city(), chunk, 0, new PiecesContainer(container.pieces()));
            final ChunkAccess startChunk = level.getChunk(chunk.x(), chunk.z());
            startChunk.setStartForStructure(world.city(), start);
            final BoundingBox box = start.getBoundingBox();
            for (int chunkZ = box.minZ() >> 4; chunkZ <= box.maxZ() >> 4; chunkZ++) {
                for (int chunkX = box.minX() >> 4; chunkX <= box.maxX() >> 4; chunkX++) {
                    createReferences(
                            level,
                            world,
                            level.getChunk(chunkX, chunkZ),
                            Map.of(chunk, startChunk));
                }
            }
            return new Ship(ship.get(), pivot);
        }
        throw new AssertionError("the flat sea made no city with a ship");
    }

    private interface IShipMove {
        int by(BoundingBox ship);
    }

    /**
     * An iceberg whose blocks reach into the box of an End city's ship leaves the box as it was.
     * Icebergs are features placed after the structure of their own chunk's step and before or
     * after the pieces of the chunks around it, so the ship's own placement cannot clear them.
     */
    @ServerGameTest(maxTicks = 400)
    public static void icebergsLeaveTheHullOfAnEndCityShipAlone(final GameTestHelper helper) {
        final World world = sea(helper);
        final BoundingBox hull = registerShip(helper, world, ICEBERG_CHUNK, box -> 0).hull();
        assertIcebergsLeave(helper, world, hull);
        helper.succeed();
    }

    /**
     * Runs icebergs of {@link #FEATURE_SEEDS} seeds into {@code hull} and, as a control, into a
     * copy of it {@link #CONTROL_OFFSET} blocks away where no ship stands, and asserts that the
     * control box fills and the ship's stays free of ice.
     */
    private static void assertIcebergsLeave(
            final GameTestHelper helper, final World world, final BoundingBox hull) {
        final ServerLevel level = helper.getLevel();
        final BlockPos centre = hull.getCenter();
        final BlockPos origin = new BlockPos(centre.getX(), world.seaLevel(), centre.getZ());
        final IcebergFeature iceberg = new IcebergFeature(Blocks.PACKED_ICE.defaultBlockState());
        for (long seed = 0; seed < FEATURE_SEEDS; seed++) {
            iceberg.place(
                    level,
                    world.generator(),
                    new LegacyRandomSource(seed),
                    origin.offset(CONTROL_OFFSET, 0, 0));
            iceberg.place(level, world.generator(), new LegacyRandomSource(seed), origin);
        }
        final int inControl = countIce(level, hull.moved(CONTROL_OFFSET, 0, 0));
        helper.assertTrue(
                inControl > 0,
                "the icebergs must fill a ship's box where no ship stands, to show they reach it");
        helper.assertValueEqual(countIce(level, hull), 0, "ice blocks in the ship's box");
    }

    /**
     * Blue ice spreads into air next to blue ice at or under the sea level, and a frozen ocean
     * carries the feature in the step of the structures, so it too leaves the ship's box alone. The
     * test level's sea level is its generator's (a flat world's -63), so the ship is lowered until
     * its box reaches that y.
     */
    @ServerGameTest(maxTicks = 400)
    public static void blueIceLeavesTheHullOfAnEndCityShipAlone(final GameTestHelper helper) {
        final World world = sea(helper);
        final ServerLevel level = helper.getLevel();
        final int originY = level.getSeaLevel() - 1;
        final BoundingBox hull =
                registerShip(helper, world, BLUE_ICE_CHUNK, box -> originY - box.minY()).hull();
        final BlockPos origin = new BlockPos(hull.minX() - 1, originY, hull.getCenter().getZ());
        final BlueIceFeature blueIce = new BlueIceFeature();
        for (int copy = 0; copy < 2; copy++) {
            final BlockPos at = origin.offset(copy * CONTROL_OFFSET, 0, 0);
            for (int y = 0; y < POCKET_HEIGHT; y++) {
                for (int dz = -POCKET_RADIUS; dz <= POCKET_RADIUS; dz++) {
                    for (int dx = -1; dx <= POCKET_RADIUS; dx++) {
                        level.setBlock(at.offset(dx, y, dz), Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
            level.setBlock(at, Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(at.west(), Blocks.PACKED_ICE.defaultBlockState(), 2);
        }
        for (long seed = 0; seed < FEATURE_SEEDS; seed++) {
            final RandomSource random = new LegacyRandomSource(seed);
            blueIce.place(level, world.generator(), random, origin.offset(CONTROL_OFFSET, 0, 0));
            blueIce.place(level, world.generator(), new LegacyRandomSource(seed), origin);
        }
        helper.assertTrue(
                countIce(level, hull.moved(CONTROL_OFFSET, 0, 0)) > 0,
                "the blue ice must fill a ship's box where no ship stands, to show it reaches it");
        helper.assertValueEqual(countIce(level, hull), 0, "ice blocks in the ship's box");
        helper.succeed();
    }

    /**
     * The surface rule builds the ice of a frozen ocean in the terrain step, before any feature
     * step ({@code ChunkStatus.java:25-26}), and the ship is placed with the overwrite settings
     * ({@code EndCityPieces.java:385-386}) whose template lists every cell of its box, air included
     * (13 x 24 x 29 cells). The cells of its data markers are structure blocks, which that
     * placement skips and {@code EndCityPiece.handleDataMarker} leaves as they were ({@code
     * EndCityPieces.java:406-427}), so ice would stay in them. The test fills the box with ice and
     * places the ship piece as natural generation does: no ice is left in the box.
     */
    @ServerGameTest(maxTicks = 400)
    public static void anEndCityShipPlacementClearsTheSurfaceIceInItsBox(
            final GameTestHelper helper) {
        final World world = sea(helper);
        final ServerLevel level = helper.getLevel();
        final Ship ship = registerShip(helper, world, SURFACE_ICE_CHUNK, box -> 0);
        final BoundingBox hull = ship.hull();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = hull.minY(); y <= hull.maxY(); y++) {
            for (int z = hull.minZ(); z <= hull.maxZ(); z++) {
                for (int x = hull.minX(); x <= hull.maxX(); x++) {
                    level.setBlock(pos.set(x, y, z), Blocks.PACKED_ICE.defaultBlockState(), 2);
                }
            }
        }
        helper.assertTrue(countIce(level, hull) > 0, "the box must start full of ice");
        ship.piece()
                .postProcess(
                        level,
                        level.structureManager(),
                        world.generator(),
                        new LegacyRandomSource(0L),
                        hull,
                        SURFACE_ICE_CHUNK,
                        ship.pivot());
        final List<String> left = new ArrayList<>();
        final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (int y = hull.minY(); y <= hull.maxY(); y++) {
            for (int z = hull.minZ(); z <= hull.maxZ(); z++) {
                for (int x = hull.minX(); x <= hull.maxX(); x++) {
                    if (isIce(level.getBlockState(probe.set(x, y, z)))) {
                        left.add(
                                (x - hull.minX())
                                        + ","
                                        + (y - hull.minY())
                                        + ","
                                        + (z - hull.minZ()));
                    }
                }
            }
        }
        helper.assertTrue(left.isEmpty(), "ice left in the box " + hull + " at " + left);
        helper.succeed();
    }

    /** Hands out one chunk for its position, as a chunk map does for a step's dependencies. */
    private static final class FixedHolder extends GenerationChunkHolder {
        private final ChunkAccess chunk;

        FixedHolder(final ChunkPos pos, final ChunkAccess chunk) {
            super(pos);
            this.chunk = chunk;
        }

        @Override
        public ChunkAccess getChunkIfPresentUnchecked(final ChunkStatus status) {
            return this.chunk;
        }

        @Override
        protected void addSaveDependency(final CompletableFuture<?> sync) {}

        @Override
        public int getTicketLevel() {
            return 0;
        }

        @Override
        public int getQueueLevel() {
            return 0;
        }
    }

    /**
     * The region vanilla gives the step that makes {@code status} of {@code centre}: the step's own
     * dependencies decide how far it reaches ({@code ChunkPyramid.java:23-28}). The chunks of
     * {@code given} back their positions, and a chunk with no start and no block backs every other
     * position.
     */
    private static WorldGenRegion region(
            final ServerLevel level,
            final ChunkStatus status,
            final ChunkAccess centre,
            final Map<ChunkPos, ChunkAccess> given) {
        final ChunkStep step = ChunkPyramid.GENERATION_PYRAMID.getStepTo(status);
        final ChunkAccess empty =
                new ProtoChunk(
                        centre.getPos(),
                        UpgradeData.EMPTY,
                        level,
                        level.palettedContainerFactory(),
                        null);
        final StaticCache2D<GenerationChunkHolder> cache =
                StaticCache2D.create(
                        centre.getPos().x(),
                        centre.getPos().z(),
                        step.directDependencies().getRadius(),
                        (x, z) -> {
                            final ChunkPos pos = new ChunkPos(x, z);
                            return new FixedHolder(pos, given.getOrDefault(pos, empty));
                        });
        return new WorldGenRegion(level, cache, step, centre);
    }

    /**
     * Vanilla's STRUCTURE_REFERENCES step of {@code chunk} ({@code ChunkStatusTasks.java:73-77}),
     * which reads the starts of the chunks up to eight chunks around it. Only the chunks of {@code
     * given} hold a start.
     */
    private static void createReferences(
            final ServerLevel level,
            final World world,
            final ChunkAccess chunk,
            final Map<ChunkPos, ChunkAccess> given) {
        final Map<ChunkPos, ChunkAccess> chunks = new HashMap<>(given);
        chunks.put(chunk.getPos(), chunk);
        final WorldGenRegion region =
                region(level, ChunkStatus.STRUCTURE_REFERENCES, chunk, chunks);
        world.generator()
                .createReferences(
                        region, level.structureManager().forWorldGenRegion(region), chunk);
    }

    /**
     * The region vanilla gives the FEATURES step of {@code centre}. The level's chunks back the
     * {@link #FEATURE_READ_CHUNKS} chunks around the centre, except the ones in {@code replaced}.
     */
    private static WorldGenRegion featuresRegion(
            final ServerLevel level,
            final ChunkPos centre,
            final Map<ChunkPos, ChunkAccess> replaced) {
        final Map<ChunkPos, ChunkAccess> chunks = new HashMap<>();
        ChunkPos.rangeClosed(centre, FEATURE_READ_CHUNKS)
                .forEach(pos -> chunks.put(pos, level.getChunk(pos.x(), pos.z())));
        chunks.putAll(replaced);
        return region(level, ChunkStatus.FEATURES, chunks.get(centre), chunks);
    }

    /** The chunk as the chunk storage gives it back after it saved it. */
    private static ProtoChunk saveAndLoad(final ServerLevel level, final ChunkAccess chunk) {
        final CompoundTag saved = SerializableChunkData.copyOf(level, chunk).write();
        return SerializableChunkData.parse(level, level.palettedContainerFactory(), saved)
                .read(
                        level,
                        level.getPoiManager(),
                        new RegionStorageInfo("test", level.dimension(), "chunk"),
                        chunk.getPos());
    }

    private static ProtoChunk emptyProtoChunk(final ServerLevel level, final ChunkPos pos) {
        final ProtoChunk chunk =
                new ProtoChunk(
                        pos, UpgradeData.EMPTY, level, level.palettedContainerFactory(), null);
        chunk.setPersistedStatus(ChunkStatus.STRUCTURE_REFERENCES);
        return chunk;
    }

    /**
     * Runs icebergs of {@link #FEATURE_SEEDS} seeds through the FEATURES region of {@code centre},
     * from its east edge, and counts the ice in {@code box}.
     */
    private static int icebergsThroughRegion(
            final WorldGenRegion region,
            final World world,
            final ChunkPos centre,
            final BoundingBox box) {
        final BlockPos origin =
                new BlockPos(centre.getMaxBlockX(), world.seaLevel(), centre.getMiddleBlockZ());
        final IcebergFeature iceberg = new IcebergFeature(Blocks.PACKED_ICE.defaultBlockState());
        for (long seed = 0; seed < FEATURE_SEEDS; seed++) {
            iceberg.place(region, world.generator(), new LegacyRandomSource(seed), origin);
        }
        return countIce(region, box);
    }

    /**
     * Runs icebergs through the FEATURES region of {@code centre} and asserts that {@code hull},
     * the box of a ship in the chunk east of it, stays free of ice, and that the same icebergs fill
     * the same box {@link #CONTROL_OFFSET} blocks away, where no ship stands.
     */
    private static void assertRegionIcebergsLeave(
            final GameTestHelper helper,
            final World world,
            final ChunkPos centre,
            final Map<ChunkPos, ChunkAccess> replaced,
            final Map<ChunkPos, ChunkAccess> controlReplaced,
            final BoundingBox hull) {
        final ServerLevel level = helper.getLevel();
        final ChunkPos control =
                new ChunkPos(centre.x() + CONTROL_OFFSET / SECTION_BLOCKS, centre.z());
        final int inControl =
                icebergsThroughRegion(
                        featuresRegion(level, control, controlReplaced),
                        world,
                        control,
                        hull.moved(CONTROL_OFFSET, 0, 0));
        helper.assertTrue(
                inControl > 0,
                "the icebergs must fill a ship's box where no ship stands, to show they reach it");
        helper.assertValueEqual(
                icebergsThroughRegion(featuresRegion(level, centre, replaced), world, centre, hull),
                0,
                "ice blocks in the ship's box");
    }

    /** The ship of {@code start}, with its box in the chunk east of {@code centre}. */
    private static Ship shipInTheChunkEastOf(
            final GameTestHelper helper,
            final World world,
            final ChunkPos centre,
            final ChunkPos start,
            final IShipMove dy) {
        return registerShip(
                helper,
                world,
                start,
                dy,
                box -> (centre.x() + 1) * SECTION_BLOCKS - box.minX(),
                box -> centre.getMiddleBlockZ() - box.getCenter().getZ());
    }

    /**
     * A FEATURES step reads the structure references of the nine chunks it may write into, but a
     * start only up to {@link ChunkStatus#MAX_STRUCTURE_DISTANCE} chunks from its centre ({@code
     * StructureManager.java:70-77}, {@code WorldGenRegion.java:131-163}). A reference of the chunk
     * east of the centre names a start nine chunks away, which the region cannot give. The lookup
     * must not throw, and must guard both the ship of a start eight chunks away whose ship reaches
     * the chunk west of the centre and the ship of the start nine chunks away.
     */
    @ServerGameTest(maxTicks = 400)
    public static void aFeaturesRegionReadsOnlyTheStartsItMayRead(final GameTestHelper helper) {
        final World world = sea(helper);
        final ServerLevel level = helper.getLevel();
        final ChunkPos centre = REGION_CHUNK;
        final int reach = ChunkStatus.MAX_STRUCTURE_DISTANCE;
        final ChunkPos farStart = new ChunkPos(centre.x() + reach + 1, centre.z());
        final ChunkPos nearStart = new ChunkPos(centre.x() - reach, centre.z());
        final Ship far =
                registerShip(
                        helper,
                        world,
                        farStart,
                        box -> 0,
                        box -> (centre.x() + 1) * SECTION_BLOCKS - box.minX(),
                        box -> centre.getMiddleBlockZ() - box.getCenter().getZ());
        final Ship near =
                registerShip(
                        helper,
                        world,
                        nearStart,
                        box -> 0,
                        box -> centre.getMinBlockX() - 1 - box.maxX(),
                        box -> centre.getMiddleBlockZ() - box.getCenter().getZ());
        final BlockPos origin =
                new BlockPos(centre.getMiddleBlockX(), world.seaLevel(), centre.getMiddleBlockZ());
        helper.assertTrue(
                level.getChunk(centre.x() + 1, centre.z())
                        .getReferencesForStructure(world.city())
                        .contains(farStart.pack()),
                "the chunk east of the centre must reference the start nine chunks away");
        final WorldGenRegion region =
                featuresRegion(
                        level,
                        centre,
                        Map.of(nearStart, level.getChunk(nearStart.x(), nearStart.z())));
        final ShipIceGuard.Placement previous = ShipIceGuard.push(region, origin);
        try {
            helper.assertTrue(
                    ShipIceGuard.blocks(near.hull().getCenter()),
                    "the ship of the start eight chunks away must be guarded");
            helper.assertTrue(
                    ShipIceGuard.blocks(far.hull().getCenter()),
                    "the ship of the start nine chunks away must be guarded");
            helper.assertFalse(
                    ShipIceGuard.blocks(origin), "the region's own middle holds no ship");
        } finally {
            ShipIceGuard.restore(previous);
        }
        helper.succeed();
    }

    /**
     * A ship moored as far from its start as the placement area allows, eight chunks, reaches the
     * chunk east of a FEATURES step's centre whose start is nine chunks from that centre. The
     * region cannot give that start, so the icebergs the step places at the east edge of its centre
     * must still leave the ship's box free.
     */
    @ServerGameTest(maxTicks = 400)
    public static void anIcebergLeavesAShipMooredEightChunksFromItsStart(
            final GameTestHelper helper) {
        final World world = sea(helper);
        final ChunkPos centre = BOUNDARY_CHUNK;
        final ChunkPos start =
                new ChunkPos(centre.x() + ChunkStatus.MAX_STRUCTURE_DISTANCE + 1, centre.z());
        final BoundingBox hull =
                shipInTheChunkEastOf(helper, world, centre, start, box -> 0).hull();
        helper.assertTrue(
                hull.minX()
                        >= start.getMinBlockX()
                                - SectionPos.sectionToBlockCoord(
                                        ChunkStatus.MAX_STRUCTURE_DISTANCE),
                "the ship must lie within eight chunks of its start");
        assertRegionIcebergsLeave(helper, world, centre, Map.of(), Map.of(), hull);
        helper.succeed();
    }

    /**
     * A dry city keeps vanilla's ship position, which no mooring chose, and its ship can stand
     * beside frozen water as well. The icebergs a FEATURES step places beside it must leave its box
     * free when the city's start lies nine chunks from the step's centre.
     */
    @ServerGameTest(maxTicks = 400)
    public static void anIcebergLeavesTheShipOfADryCity(final GameTestHelper helper) {
        final World world =
                World.flat(
                        helper,
                        new FixedBiomeSource(
                                EndCityAtSeaGameTests.biome(helper, Biomes.FROZEN_OCEAN)),
                        0,
                        Blocks.WATER.defaultBlockState());
        final ChunkPos centre = DRY_CHUNK;
        final ChunkPos start =
                new ChunkPos(centre.x() + ChunkStatus.MAX_STRUCTURE_DISTANCE + 1, centre.z());
        helper.assertFalse(world.layout(start, 0).wet(), "the city must stand on dry ground");
        final BoundingBox hull =
                shipInTheChunkEastOf(
                                helper,
                                world,
                                centre,
                                start,
                                box -> world.seaLevel() - DRY_SHIP_DROP - box.minY())
                        .hull();
        assertRegionIcebergsLeave(helper, world, centre, Map.of(), Map.of(), hull);
        helper.succeed();
    }

    /**
     * The step that makes the structure references of a chunk is not the step that decorates its
     * neighbour: the chunk is saved and loaded between them. The ship's box a chunk was given at
     * the first step must still guard the ship after the chunk comes back from storage.
     */
    @ServerGameTest(maxTicks = 400)
    public static void aShipBoxSurvivesSavingTheChunkThatHoldsIt(final GameTestHelper helper) {
        final World world = sea(helper);
        final ServerLevel level = helper.getLevel();
        final ChunkPos centre = SAVED_CHUNK;
        final ChunkPos start =
                new ChunkPos(centre.x() + ChunkStatus.MAX_STRUCTURE_DISTANCE + 1, centre.z());
        final BoundingBox hull =
                shipInTheChunkEastOf(helper, world, centre, start, box -> 0).hull();
        final ChunkPos east = new ChunkPos(centre.x() + 1, centre.z());
        final ProtoChunk beforeSave = emptyProtoChunk(level, east);
        createReferences(
                level, world, beforeSave, Map.of(start, level.getChunk(start.x(), start.z())));
        helper.assertTrue(
                beforeSave.getReferencesForStructure(world.city()).contains(start.pack()),
                "the chunk east of the centre must reference the start nine chunks away");
        final ChunkPos controlEast =
                new ChunkPos(east.x() + CONTROL_OFFSET / SECTION_BLOCKS, east.z());
        assertRegionIcebergsLeave(
                helper,
                world,
                centre,
                Map.of(east, saveAndLoad(level, beforeSave)),
                Map.of(controlEast, emptyProtoChunk(level, controlEast)),
                hull);
        helper.succeed();
    }

    /**
     * The server's resource reload clears the template cache ({@code MinecraftServer.java:1538},
     * {@code StructureTemplateManager.java:116-118}), so a ship piece a start kept holds a template
     * object the manager no longer hands out. The guard still finds it.
     */
    @ServerGameTest(maxTicks = 400)
    public static void aShipStaysGuardedAfterAResourceReload(final GameTestHelper helper) {
        final World world = sea(helper);
        final Ship ship = registerShip(helper, world, RELOAD_CHUNK, box -> 0);
        final MinecraftServer server = helper.getLevel().getServer();
        final StructureTemplate before = world.templates().getOrCreate(EndCityAtSeaGameTests.SHIP);
        server.getStructureTemplateManager().onResourceManagerReload(server.getResourceManager());
        helper.assertTrue(
                world.templates().getOrCreate(EndCityAtSeaGameTests.SHIP) != before,
                "the reload must give the ship template as a new object");
        assertIcebergsLeave(helper, world, ship.hull());
        helper.succeed();
    }

    /**
     * Only a ship's marker cells lose their ice: another End city piece keeps vanilla's placement,
     * which leaves the cell of a data marker as it was ({@code EndCityPieces.java:406-427}).
     */
    @ServerGameTest(maxTicks = 400)
    public static void aNonShipEndCityPieceKeepsTheIceInItsMarkerCells(
            final GameTestHelper helper) {
        final World world = sea(helper);
        final ServerLevel level = helper.getLevel();
        final BlockPos at =
                new BlockPos(
                        PIECE_CHUNK.getMinBlockX(), world.seaLevel(), PIECE_CHUNK.getMinBlockZ());
        EndCityPieces.EndCityPiece piece = null;
        List<BlockPos> markers = List.of();
        for (String name : NON_SHIP_PIECES) {
            final EndCityPieces.EndCityPiece candidate =
                    new EndCityPieces.EndCityPiece(
                            world.templates(), name, at, Rotation.NONE, true);
            markers =
                    candidate
                            .template()
                            .filterBlocks(at, candidate.placeSettings(), Blocks.STRUCTURE_BLOCK)
                            .stream()
                            .map(StructureTemplate.StructureBlockInfo::pos)
                            .toList();
            if (!markers.isEmpty()) {
                piece = candidate;
                break;
            }
        }
        helper.assertTrue(piece != null, "one of the pieces must hold a data marker");
        final BoundingBox box = piece.getBoundingBox();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    level.setBlock(pos.set(x, y, z), Blocks.PACKED_ICE.defaultBlockState(), 2);
                }
            }
        }
        final int before = countIce(level, box);
        piece.postProcess(
                level,
                level.structureManager(),
                world.generator(),
                new LegacyRandomSource(0L),
                box,
                PIECE_CHUNK,
                at);
        helper.assertTrue(
                countIce(level, box) < before, "the piece must replace the ice around its markers");
        for (BlockPos marker : markers) {
            helper.assertTrue(
                    isIce(level.getBlockState(marker)),
                    "the marker cell " + marker + " must keep its ice");
        }
        helper.succeed();
    }

    /** End city templates that may hold data markers; the test takes the first that does. */
    private static final List<String> NON_SHIP_PIECES =
            List.of(
                    "tower_top",
                    "third_floor_c",
                    "third_floor_b",
                    "second_floor_1",
                    "second_floor_2",
                    "base_floor",
                    "fat_tower_top");
}
