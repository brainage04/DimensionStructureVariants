package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.EndCityAtSeaGameTests.World;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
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

    private EndShipIceGameTests() {}

    /** The ship piece, and the pivot vanilla places every piece of its start around. */
    private record Ship(StructurePiece piece, BlockPos pivot) {
        BoundingBox hull() {
            return piece.getBoundingBox();
        }
    }

    private static boolean isIce(BlockState state) {
        return state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE)
                || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.ICE);
    }

    private static int countIce(ServerLevel level, BoundingBox box) {
        int ice = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    if (isIce(level.getBlockState(pos.set(x, y, z)))) ice++;
                }
            }
        }
        return ice;
    }

    /** A flat sea whose cities have ships; the ice is placed by the test, whatever the biome. */
    private static World sea(GameTestHelper helper) {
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
            GameTestHelper helper, World world, ChunkPos chunk, ShipMove dy) {
        return registerShip(helper, world, chunk, dy, box -> 0);
    }

    /** As above, with the ship also moved east by {@code dx} blocks before its start is made. */
    private static Ship registerShip(
            GameTestHelper helper, World world, ChunkPos chunk, ShipMove dy, ShipMove dx) {
        ServerLevel level = helper.getLevel();
        for (long seed = 0; seed < EndCityAtSeaGameTests.FLAT_SEEDS; seed++) {
            Optional<Structure.GenerationStub> stub =
                    world.city().findValidGenerationPoint(world.context(chunk, seed));
            if (stub.isEmpty()) continue;
            PiecesContainer container = stub.get().getPiecesBuilder().build();
            Optional<StructurePiece> ship =
                    container.pieces().stream().filter(world::isShip).findFirst();
            if (ship.isEmpty()) continue;
            BoundingBox before = ship.get().getBoundingBox();
            ship.get().move(dx.by(before), dy.by(before), 0);
            BoundingBox first = container.pieces().getFirst().getBoundingBox();
            BlockPos pivot =
                    new BlockPos(first.getCenter().getX(), first.minY(), first.getCenter().getZ());
            StructureStart start =
                    new StructureStart(
                            world.city(), chunk, 0, new PiecesContainer(container.pieces()));
            level.getChunk(chunk.x(), chunk.z()).setStartForStructure(world.city(), start);
            BoundingBox box = start.getBoundingBox();
            for (int chunkZ = box.minZ() >> 4; chunkZ <= box.maxZ() >> 4; chunkZ++) {
                for (int chunkX = box.minX() >> 4; chunkX <= box.maxX() >> 4; chunkX++) {
                    level.getChunk(chunkX, chunkZ)
                            .addReferenceForStructure(world.city(), chunk.pack());
                }
            }
            return new Ship(ship.get(), pivot);
        }
        throw new AssertionError("the flat sea made no city with a ship");
    }

    private interface ShipMove {
        int by(BoundingBox ship);
    }

    /**
     * An iceberg whose blocks reach into the box of an End city's ship leaves the box as it was.
     * Icebergs are features placed after the structure of their own chunk's step and before or
     * after the pieces of the chunks around it, so the ship's own placement cannot clear them.
     */
    public static void icebergsLeaveTheHullOfAnEndCityShipAlone(GameTestHelper helper) {
        World world = sea(helper);
        BoundingBox hull = registerShip(helper, world, ICEBERG_CHUNK, box -> 0).hull();
        assertIcebergsLeave(helper, world, hull);
        helper.succeed();
    }

    /**
     * Runs icebergs of {@link #FEATURE_SEEDS} seeds into {@code hull} and, as a control, into a
     * copy of it {@link #CONTROL_OFFSET} blocks away where no ship stands, and asserts that the
     * control box fills and the ship's stays free of ice.
     */
    private static void assertIcebergsLeave(GameTestHelper helper, World world, BoundingBox hull) {
        ServerLevel level = helper.getLevel();
        BlockPos centre = hull.getCenter();
        BlockPos origin = new BlockPos(centre.getX(), world.seaLevel(), centre.getZ());
        IcebergFeature iceberg = new IcebergFeature(Blocks.PACKED_ICE.defaultBlockState());
        for (long seed = 0; seed < FEATURE_SEEDS; seed++) {
            iceberg.place(
                    level,
                    world.generator(),
                    new LegacyRandomSource(seed),
                    origin.offset(CONTROL_OFFSET, 0, 0));
            iceberg.place(level, world.generator(), new LegacyRandomSource(seed), origin);
        }
        int inControl = countIce(level, hull.moved(CONTROL_OFFSET, 0, 0));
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
    public static void blueIceLeavesTheHullOfAnEndCityShipAlone(GameTestHelper helper) {
        World world = sea(helper);
        ServerLevel level = helper.getLevel();
        int originY = level.getSeaLevel() - 1;
        BoundingBox hull =
                registerShip(helper, world, BLUE_ICE_CHUNK, box -> originY - box.minY()).hull();
        BlockPos origin = new BlockPos(hull.minX() - 1, originY, hull.getCenter().getZ());
        BlueIceFeature blueIce = new BlueIceFeature();
        for (int copy = 0; copy < 2; copy++) {
            BlockPos at = origin.offset(copy * CONTROL_OFFSET, 0, 0);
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
            RandomSource random = new LegacyRandomSource(seed);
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
    public static void anEndCityShipPlacementClearsTheSurfaceIceInItsBox(GameTestHelper helper) {
        World world = sea(helper);
        ServerLevel level = helper.getLevel();
        Ship ship = registerShip(helper, world, SURFACE_ICE_CHUNK, box -> 0);
        BoundingBox hull = ship.hull();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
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
        List<String> left = new ArrayList<>();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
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

    /** Hands out the level's chunk at its position, for the positions the test chose to load. */
    private static final class LoadedHolder extends GenerationChunkHolder {
        private final ServerLevel level;
        private final Set<ChunkPos> loaded;

        LoadedHolder(ServerLevel level, ChunkPos pos, Set<ChunkPos> loaded) {
            super(pos);
            this.level = level;
            this.loaded = loaded;
        }

        @Override
        public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) {
            return loaded.contains(pos) ? level.getChunk(pos.x(), pos.z()) : null;
        }

        @Override
        protected void addSaveDependency(CompletableFuture<?> sync) {}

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
     * The region vanilla gives the FEATURES step of {@code centre}: the step's own dependencies
     * decide which chunk is readable at which status ({@code ChunkPyramid.java:23-28}). Only the
     * chunks in {@code loaded} are backed by the level's chunks.
     */
    private static WorldGenRegion featuresRegion(
            ServerLevel level, ChunkPos centre, Set<ChunkPos> loaded) {
        ChunkStep step = ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES);
        StaticCache2D<GenerationChunkHolder> cache =
                StaticCache2D.create(
                        centre.x(),
                        centre.z(),
                        step.directDependencies().getRadius(),
                        (x, z) -> new LoadedHolder(level, new ChunkPos(x, z), loaded));
        return new WorldGenRegion(level, cache, step, level.getChunk(centre.x(), centre.z()));
    }

    /**
     * A FEATURES step reads the structure references of the nine chunks it may write into, but a
     * start only up to {@link ChunkStatus#MAX_STRUCTURE_DISTANCE} chunks from its centre ({@code
     * StructureManager.java:70-77}, {@code WorldGenRegion.java:131-163}). A reference of the chunk
     * east of the centre names a start nine chunks away, which the region cannot give. The lookup
     * must not throw, and must find the ship of a start eight chunks away whose ship reaches the
     * chunk west of the centre.
     */
    public static void aFeaturesRegionReadsOnlyTheStartsItMayRead(GameTestHelper helper) {
        World world = sea(helper);
        ServerLevel level = helper.getLevel();
        ChunkPos centre = REGION_CHUNK;
        int reach = ChunkStatus.MAX_STRUCTURE_DISTANCE;
        ChunkPos farStart = new ChunkPos(centre.x() + reach + 1, centre.z());
        ChunkPos nearStart = new ChunkPos(centre.x() - reach, centre.z());
        Ship far =
                registerShip(
                        helper,
                        world,
                        farStart,
                        box -> 0,
                        box -> (centre.x() + 1) * SECTION_BLOCKS - box.minX());
        Ship near =
                registerShip(
                        helper,
                        world,
                        nearStart,
                        box -> 0,
                        box -> centre.getMinBlockX() - 1 - box.maxX());
        BlockPos origin =
                new BlockPos(centre.getMiddleBlockX(), world.seaLevel(), centre.getMiddleBlockZ());
        helper.assertTrue(
                level.getChunk(centre.x() + 1, centre.z())
                        .getReferencesForStructure(world.city())
                        .contains(farStart.pack()),
                "the chunk east of the centre must reference the start nine chunks away");
        Set<ChunkPos> loaded = new HashSet<>();
        ChunkPos.rangeClosed(centre, 1).forEach(loaded::add);
        loaded.add(nearStart);
        WorldGenRegion region = featuresRegion(level, centre, loaded);
        ShipIceGuard.Placement previous = ShipIceGuard.push(region, origin);
        try {
            helper.assertTrue(
                    ShipIceGuard.blocks(near.hull().getCenter()),
                    "the ship of the start eight chunks away must be guarded");
            helper.assertFalse(
                    ShipIceGuard.blocks(origin), "the region's own middle holds no ship");
        } finally {
            ShipIceGuard.restore(previous);
        }
        helper.assertTrue(far.hull().minX() > centre.getMaxBlockX(), "the far ship lies east");
        helper.succeed();
    }

    /**
     * The server's resource reload clears the template cache ({@code MinecraftServer.java:1538},
     * {@code StructureTemplateManager.java:116-118}), so a ship piece a start kept holds a template
     * object the manager no longer hands out. The guard still finds it.
     */
    public static void aShipStaysGuardedAfterAResourceReload(GameTestHelper helper) {
        World world = sea(helper);
        Ship ship = registerShip(helper, world, RELOAD_CHUNK, box -> 0);
        MinecraftServer server = helper.getLevel().getServer();
        StructureTemplate before = world.templates().getOrCreate(EndCityAtSeaGameTests.SHIP);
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
    public static void aNonShipEndCityPieceKeepsTheIceInItsMarkerCells(GameTestHelper helper) {
        World world = sea(helper);
        ServerLevel level = helper.getLevel();
        BlockPos at =
                new BlockPos(
                        PIECE_CHUNK.getMinBlockX(), world.seaLevel(), PIECE_CHUNK.getMinBlockZ());
        EndCityPieces.EndCityPiece piece = null;
        List<BlockPos> markers = List.of();
        for (String name : NON_SHIP_PIECES) {
            EndCityPieces.EndCityPiece candidate =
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
        BoundingBox box = piece.getBoundingBox();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    level.setBlock(pos.set(x, y, z), Blocks.PACKED_ICE.defaultBlockState(), 2);
                }
            }
        }
        int before = countIce(level, box);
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
