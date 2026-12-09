package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

class WeightedPickTest {
    private static int[] array(List<Integer> weights) {
        return weights.stream().mapToInt(Integer::intValue).toArray();
    }

    private static final int WALL_WIDTH = 40;
    private static final int WALL_HEIGHT = 12;
    private static final int SHARE_TOLERANCE_PERCENT = 3;

    private static int[][] wall(int[] weights, int z) {
        WeightedPick pick = new WeightedPick(weights);
        int[][] wall = new int[WALL_HEIGHT][WALL_WIDTH];
        for (int y = 0; y < WALL_HEIGHT; y++) {
            for (int x = 0; x < WALL_WIDTH; x++) {
                wall[y][x] = pick.index(net.minecraft.core.BlockPos.asLong(x - 700, y + 60, z));
            }
        }
        return wall;
    }

    @Example
    void aTwoWayPickIsNeitherACheckerboardNorRepeatedRows() {
        for (int z : new int[] {0, 513, -2077}) {
            int[][] wall = wall(new int[] {1, 1}, z);
            for (int y = 0; y < WALL_HEIGHT; y++) {
                int equalAcross = 0;
                for (int x = 1; x < WALL_WIDTH; x++)
                    if (wall[y][x] == wall[y][x - 1]) equalAcross++;
                assertTrue(
                        equalAcross >= (WALL_WIDTH - 1) / 5
                                && equalAcross <= 4 * (WALL_WIDTH - 1) / 5,
                        "row "
                                + y
                                + " repeats or alternates: "
                                + equalAcross
                                + " equal neighbours");
                if (y == 0) continue;
                int equalBelow = 0;
                for (int x = 0; x < WALL_WIDTH; x++) if (wall[y][x] == wall[y - 1][x]) equalBelow++;
                assertTrue(
                        equalBelow >= WALL_WIDTH / 5 && equalBelow <= 4 * WALL_WIDTH / 5,
                        "rows " + (y - 1) + " and " + y + " repeat or invert: " + equalBelow);
            }
        }
    }

    @Example
    void everyWeightKeepsItsShareOnAWall() {
        int[] weights = {2, 2, 1};
        int total = 5;
        int[] counts = new int[weights.length];
        int cells = 0;
        for (int z = 0; z < 40; z++) {
            for (int[] row : wall(weights, z)) {
                for (int index : row) {
                    counts[index]++;
                    cells++;
                }
            }
        }
        for (int i = 0; i < weights.length; i++) {
            int percent = 100 * counts[i] / cells;
            int expected = 100 * weights[i] / total;
            assertTrue(
                    Math.abs(percent - expected) <= SHARE_TOLERANCE_PERCENT,
                    "weight " + weights[i] + " got " + percent + "% not " + expected + "%");
        }
    }

    @Property
    void picksAnOptionThatExists(
            @ForAll @Size(min = 1, max = 8) List<@IntRange(min = 1, max = 1000) Integer> weights,
            @ForAll long seed) {
        int index = new WeightedPick(array(weights)).index(seed);
        assertTrue(index >= 0 && index < weights.size(), "index " + index);
    }

    @Property
    void givesBackEachWeight(
            @ForAll @Size(min = 1, max = 8) List<@IntRange(min = 1, max = 1000) Integer> weights) {
        WeightedPick pick = new WeightedPick(array(weights));
        for (int i = 0; i < weights.size(); i++) {
            assertEquals(weights.get(i).intValue(), pick.weight(i));
        }
    }

    @Property
    void aSingleOptionIsAlwaysPicked(
            @ForAll @IntRange(min = 1, max = 1000) int weight, @ForAll long seed) {
        assertEquals(0, new WeightedPick(new int[] {weight}).index(seed));
    }

    /** The fortress_grass bricks (palettes.json) weigh 10, 3, 3 and 1. */
    @Example
    void picksEachOptionAsOftenAsItsWeight() {
        int[] weights = {10, 3, 3, 1};
        WeightedPick pick = new WeightedPick(weights);
        int[] counts = new int[weights.length];
        int seeds = 170_000;
        for (long seed = 0; seed < seeds; seed++) {
            counts[pick.index(seed)]++;
        }
        for (int i = 0; i < weights.length; i++) {
            double expected = seeds * weights[i] / 17.0D;
            assertTrue(
                    Math.abs(counts[i] - expected) < expected * 0.03D,
                    "option "
                            + i
                            + " was picked "
                            + counts[i]
                            + " times, expected about "
                            + expected);
        }
    }

    @Example
    void aSmallWeightIsPickedRarelyButNotNever() {
        WeightedPick pick = new WeightedPick(new int[] {1, 1000});
        int first = 0;
        for (long seed = 0; seed < 100_000; seed++) {
            if (pick.index(seed) == 0) first++;
        }
        assertTrue(first > 0 && first < 300, "the weight-1 option was picked " + first + " times");
    }
}
