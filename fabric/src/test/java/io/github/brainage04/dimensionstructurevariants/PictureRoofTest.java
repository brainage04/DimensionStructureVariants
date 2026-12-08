package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import net.jqwik.api.Example;

class PictureRoofTest {
    private static final int MIN_Y = 0;

    @Example
    void theFlatTopLayerIsTheFirstBedrockUnderTheGround() {
        Set<Integer> bedrock = Set.of(127, 126, 124);
        assertEquals(127, PictureRoof.flatLayerY(131, MIN_Y, bedrock::contains));
    }

    @Example
    void aColumnWithoutBedrockHasNoFlatLayer() {
        assertEquals(MIN_Y - 1, PictureRoof.flatLayerY(131, MIN_Y, y -> false));
    }
}
