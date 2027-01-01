package io.github.brainage04.dimensionstructurevariants;

import io.github.brainage04.dimensionstructurevariants.gametest.ServerGameTest;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

public final class SeaCityAlignmentRegressionGameTests {
    private static final int WATER_DEPTH = 96;
    private static final int SEED_COUNT = 96;

    private SeaCityAlignmentRegressionGameTests() {}

    @ServerGameTest(maxTicks = 400)
    public static void aFloatingShipKeepsItsGateArmAligned(final GameTestHelper helper) {
        final EndCityAtSeaGameTests.World world =
                EndCityAtSeaGameTests.World.flat(
                        helper,
                        new FixedBiomeSource(EndCityAtSeaGameTests.biome(helper, Biomes.OCEAN)),
                        WATER_DEPTH,
                        Blocks.WATER.defaultBlockState());
        final ChunkPos chunk = new ChunkPos(0, 0);
        for (long seed = 0; seed < SEED_COUNT; seed++) {
            final EndCityAtSeaGameTests.Layout layout = world.layout(chunk, seed);
            if (layout.ship(world).isEmpty()) {
                continue;
            }
            final Optional<Structure.GenerationStub> generated =
                    world.city().findValidGenerationPoint(world.context(chunk, seed));
            if (generated.isEmpty()) {
                continue;
            }
            final List<StructurePiece> actual = EndCityAtSeaGameTests.pieces(generated.get());
            helper.assertTrue(
                    actual.size() == layout.pieces().size(), "City keeps every vanilla piece");
            final int dy =
                    actual.getFirst().getBoundingBox().minY()
                            - layout.pieces().getFirst().getBoundingBox().minY();
            for (int i = 0; i < actual.size(); i++) {
                final BoundingBox expected =
                        layout.pieces().get(i).getBoundingBox().moved(0, dy, 0);
                helper.assertTrue(
                        expected.equals(actual.get(i).getBoundingBox()),
                        "Ship and gate arm must keep their vanilla relative positions, seed "
                                + seed
                                + ", piece "
                                + i
                                + ", expected "
                                + expected
                                + ", got "
                                + actual.get(i).getBoundingBox());
            }
            helper.succeed();
            return;
        }
        helper.fail("No floating ship was generated for the alignment regression");
    }
}
