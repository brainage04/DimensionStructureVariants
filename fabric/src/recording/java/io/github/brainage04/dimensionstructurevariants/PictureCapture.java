package io.github.brainage04.dimensionstructurevariants;

/**
 * Whether the client is drawing a palette picture. {@code FogRendererMixin} turns the fog off and
 * {@code SkyRendererMixin} leaves out the sun while it is. Stands in for the fog switch of
 * MinecraftModConventions' FogOffRecordings helper (feat/no-fog-recordings); DSV moves to that
 * helper once it is released.
 */
public final class PictureCapture {
    private static volatile boolean active;

    private PictureCapture() {}

    public static void setActive(boolean value) {
        active = value;
    }

    public static boolean isActive() {
        return active;
    }
}
