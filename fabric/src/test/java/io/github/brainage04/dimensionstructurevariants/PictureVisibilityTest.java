package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.jqwik.api.Example;

class PictureVisibilityTest {
    private static final PictureVisibility.Grid WALL_AT_X_5 = (x, y, z) -> x == 5;

    @Example
    void aWallHidesWhatIsBehindIt() {
        int[][] targets = {{3, 0, 0}, {8, 0, 0}, {5, 0, 0}};
        assertEquals(2, PictureVisibility.count(WALL_AT_X_5, 0.5D, 0.5D, 0.5D, targets));
        assertEquals(
                2,
                PictureVisibility.count(
                        WALL_AT_X_5,
                        10.5D,
                        0.5D,
                        0.5D,
                        new int[][] {{8, 0, 0}, {5, 0, 0}, {3, 0, 0}}));
    }

    @Example
    void aDiagonalRayPassesAWallItMisses() {
        PictureVisibility.Grid pillar = (x, y, z) -> x == 2 && z == 0;
        assertEquals(1, PictureVisibility.count(pillar, 0.5D, 0.5D, 3.5D, new int[][] {{4, 0, 0}}));
        assertEquals(0, PictureVisibility.count(pillar, 0.5D, 0.5D, 0.5D, new int[][] {{4, 0, 0}}));
    }
}
