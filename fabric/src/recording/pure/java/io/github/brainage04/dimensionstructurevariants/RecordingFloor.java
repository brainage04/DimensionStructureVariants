package io.github.brainage04.dimensionstructurevariants;

public final class RecordingFloor {
    public static final int END_PADDING_CHUNKS = 2;

    public static final int END_PADDING_BLOCKS = END_PADDING_CHUNKS * 16;

    private RecordingFloor() {}

    public static int nether(final int roofTopY) {
        return roofTopY;
    }

    public static int end(final int lowestStructureY, final int minY) {
        return Math.max(minY, lowestStructureY - END_PADDING_BLOCKS);
    }

    public static int overworld(final int minY) {
        return minY;
    }
}
