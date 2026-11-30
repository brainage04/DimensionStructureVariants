package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.EndCityAtSeaGameTests.World;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.feature.BlueIceFeature;
import net.minecraft.world.level.levelgen.feature.IcebergFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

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

    /** Blocks between a ship and the place where the same feature runs without one. */
    private static final int CONTROL_OFFSET = 800;

    /** Random seeds of the feature runs: icebergs differ in size and shape with the seed. */
    private static final int FEATURE_SEEDS = 8;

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
     * natural generation registers one. The ship is moved down by {@code dy}.
     */
    private static Ship registerShip(
            GameTestHelper helper, World world, ChunkPos chunk, ShipLift lift) {
        ServerLevel level = helper.getLevel();
        for (long seed = 0; seed < EndCityAtSeaGameTests.FLAT_SEEDS; seed++) {
            Optional<Structure.GenerationStub> stub =
                    world.city().findValidGenerationPoint(world.context(chunk, seed));
            if (stub.isEmpty()) continue;
            PiecesContainer container = stub.get().getPiecesBuilder().build();
            Optional<StructurePiece> ship =
                    container.pieces().stream().filter(world::isShip).findFirst();
            if (ship.isEmpty()) continue;
            int dy = lift.dy(ship.get().getBoundingBox());
            ship.get().move(0, dy, 0);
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

    private interface ShipLift {
        int dy(BoundingBox ship);
    }

    /**
     * An iceberg whose blocks reach into the box of an End city's ship leaves the box as it was.
     * Icebergs are features placed after the structure of their own chunk's step and before or
     * after the pieces of the chunks around it, so the ship's own placement cannot clear them.
     */
    public static void icebergsLeaveTheHullOfAnEndCityShipAlone(GameTestHelper helper) {
        World world = sea(helper);
        ServerLevel level = helper.getLevel();
        BoundingBox hull = registerShip(helper, world, ICEBERG_CHUNK, box -> 0).hull();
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
        helper.succeed();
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
}
