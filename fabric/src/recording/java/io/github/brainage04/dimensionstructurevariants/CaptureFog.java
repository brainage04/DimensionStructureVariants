package io.github.brainage04.dimensionstructurevariants;

/**
 * Whether the capture client draws without fog. Read by {@code FogRendererMixin}. Stands in for the
 * fog switch of MinecraftModConventions' FogOffRecordings helper (feat/no-fog-recordings); DSV
 * moves to that helper once it is released.
 */
public final class CaptureFog {
    private static volatile boolean off;

    private CaptureFog() {}

    public static void setOff(boolean value) {
        off = value;
    }

    public static boolean isOff() {
        return off;
    }
}
