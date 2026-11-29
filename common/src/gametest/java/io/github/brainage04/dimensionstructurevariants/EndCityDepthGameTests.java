package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.EndCityAtSeaGameTests.Layout;
import io.github.brainage04.dimensionstructurevariants.EndCityAtSeaGameTests.World;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * The depth rule of End cities in Overworld oceans ({@code EndCityDepthRule}), tested apart from
 * the floor and the ship so that dropping the rule is one small change: delete this class, its
 * three registrations and the rule.
 */
public final class EndCityDepthGameTests {
    /** Structure seeds tried on one start chunk, each with its own rotation and city. */
    private static final int SEEDS_PER_CHUNK = 24;

    /** Water over the floor, in blocks, from which a chunk is tried for the depth rule. */
    private static final int DEEP_WATER = 12;

    private EndCityDepthGameTests() {}

    /**
     * A city whose water over the floor is deeper than the tallest building stands over the surface
     * is not generated: most of it would be under water. The test rebuilds the city the way vanilla
     * builds it, at the ocean floor, and expects the structure never to accept a city that keeps
     * less than half of its height over the water. A city that keeps half is accepted unless it has
     * a ship that cannot float, which the ship tests cover.
     */
    public static void oceanCitiesMostlyUnderWaterAreRefused(GameTestHelper helper) {
        World world = World.of(helper);
        int waterSurface = world.seaLevel() - 1;
        int refused = 0;
        int accepted = 0;
        for (ChunkPos chunk : EndCityAtSeaGameTests.probes()) {
            if (refused >= EndCityAtSeaGameTests.MIN_STARTS
                    && accepted >= EndCityAtSeaGameTests.MIN_STARTS) {
                break;
            }
            int centre =
                    world.heightAt(
                            Heightmap.Types.OCEAN_FLOOR_WG,
                            chunk.getBlockX(EndCityAtSeaGameTests.START_OFFSET_IN_CHUNK),
                            chunk.getBlockZ(EndCityAtSeaGameTests.START_OFFSET_IN_CHUNK));
            if (waterSurface - centre < DEEP_WATER) continue;
            for (long seed = 0; seed < SEEDS_PER_CHUNK; seed++) {
                Layout layout = world.layout(chunk, seed);
                if (!layout.wet()) continue;
                int top = layout.tallestBuildingY(world);
                boolean keepsHalfOverWater = top - waterSurface >= waterSurface - layout.floor();
                Optional<Structure.GenerationStub> stub =
                        world.city().findValidGenerationPoint(world.context(chunk, seed));
                String where =
                        "the city at "
                                + chunk
                                + " with structure seed "
                                + seed
                                + " (floor "
                                + layout.floor()
                                + ", top "
                                + top
                                + ", water surface "
                                + waterSurface
                                + ")";
                helper.assertTrue(
                        keepsHalfOverWater || stub.isEmpty(),
                        where + " keeps less than half of its height over the water");
                helper.assertTrue(
                        !keepsHalfOverWater || stub.isPresent() || layout.ship(world).isPresent(),
                        where + " keeps half of its height over the water and has no ship");
                if (stub.isPresent()) {
                    accepted++;
                } else if (!keepsHalfOverWater) {
                    refused++;
                }
            }
        }
        helper.assertTrue(
                refused >= EndCityAtSeaGameTests.MIN_STARTS
                        && accepted >= EndCityAtSeaGameTests.MIN_STARTS,
                "the probes held " + refused + " refusable and " + accepted + " acceptable cities");
        helper.succeed();
    }
}
