package io.github.brainage04.dimensionstructurevariants;

import java.util.function.IntPredicate;

/** Where a picture of a Nether stage cuts a column of the roof. */
public final class PictureRoof {
    private PictureRoof() {}

    /**
     * The height of the roof's flat top layer in a column: the first bedrock found going down from
     * {@code fromY}, or {@code minY - 1} when there is none. The ragged bedrock layers under it are
     * cleared with everything else, so the picture keeps only this layer.
     */
    public static int flatLayerY(int fromY, int minY, IntPredicate isBedrock) {
        int y = fromY;
        while (y >= minY && !isBedrock.test(y)) y--;
        return y >= minY ? y : minY - 1;
    }
}
