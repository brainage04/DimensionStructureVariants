package io.github.brainage04.dimensionstructurevariants.recording;

import io.github.brainage04.dimensionstructurevariants.CameraPlan;
import io.github.brainage04.dimensionstructurevariants.ShowcaseCamera;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.jspecify.annotations.Nullable;

/** Places the camera on its orbit for every frame, while the player stands still at the centre. */
public final class OrbitCamera {
    /** A turn of one degree a tick, 20 a second. */
    public static final double FRAMES_PER_TICK =
            CameraPlan.SHOT_FRAMES / (360.0D * CameraPlan.REVOLUTIONS);

    private static CameraPlan.@Nullable Plan plan;
    private static int tick;
    private static boolean turning;

    static {
        ClientTickEvents.END_CLIENT_TICK.register(
                _ -> {
                    if (turning) {
                        tick++;
                    }
                });
    }

    private OrbitCamera() {}

    public static void hold(final CameraPlan.Plan next, final int atTick) {
        plan = next;
        tick = atTick;
        turning = false;
    }

    public static void turn() {
        turning = true;
    }

    public static int tick() {
        return tick;
    }

    public static boolean isActive() {
        return plan != null;
    }

    public static ShowcaseCamera.@Nullable Pose pose(final float partialTicks) {
        return plan == null
                ? null
                : plan.at((tick + (turning ? partialTicks : 0.0F)) * FRAMES_PER_TICK);
    }
}
