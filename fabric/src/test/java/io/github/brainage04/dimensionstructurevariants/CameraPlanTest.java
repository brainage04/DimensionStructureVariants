package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.jqwik.api.Example;

class CameraPlanTest {
    private static final double CENTRE_X = 1000.0D;
    private static final double CENTRE_Y = 70.0D;
    private static final double CENTRE_Z = -300.0D;
    private static final double RADIUS = 45.0D;
    private static final double MINIMUM_Y = 65.5D;
    private static final double CEILING = 318.0D;
    private static final double HEIGHT = 86.37866054D;
    private static final double YAW_STEP = 0.75D;
    private static final double EPSILON = 1.0E-6D;

    private static ShowcaseCamera.Orbit orbit() {
        return new ShowcaseCamera.Orbit(
                CENTRE_X, CENTRE_Y, CENTRE_Z, RADIUS, MINIMUM_Y, CEILING, 0.0D);
    }

    private static void assertPose(
            final ShowcaseCamera.Pose pose, final double x, final double z, final double yaw) {
        assertEquals(x, pose.x(), EPSILON);
        assertEquals(HEIGHT, pose.y(), EPSILON);
        assertEquals(z, pose.z(), EPSILON);
        assertEquals(yaw, pose.yaw(), EPSILON);
        assertEquals(20.0D, pose.pitch(), EPSILON);
    }

    private static double angleBetween(final double from, final double to) {
        double difference = (to - from) % 360.0D;
        if (difference > 180.0D) {
            difference -= 360.0D;
        }
        if (difference <= -180.0D) {
            difference += 360.0D;
        }
        return difference;
    }

    @Example
    void theOrbitMakesHalfATurnAtConstantElevationInFourSeconds() {
        final ShowcaseCamera.Orbit orbit = orbit();
        assertEquals(4, CameraPlan.SHOT_SECONDS);
        assertEquals(240, CameraPlan.SHOT_FRAMES);
        assertEquals(120, CameraPlan.PALETTE_FRAME);
        assertPose(orbit.atFrame(0), CENTRE_X + RADIUS, CENTRE_Z, 90.0D);
        assertPose(orbit.atFrame(120), CENTRE_X, CENTRE_Z + RADIUS, -180.0D);
        assertPose(orbit.atFrame(240), CENTRE_X - RADIUS, CENTRE_Z, -90.0D);
        assertEquals(-20.0D, orbit.finalUpAngle(), EPSILON);
    }

    @Example
    void everyFrameStepIsTheSameAcrossThePaletteSwitch() {
        final ShowcaseCamera.Orbit orbit = orbit();
        for (int frame = 1; frame <= CameraPlan.SHOT_FRAMES; frame++) {
            final ShowcaseCamera.Pose before = orbit.atFrame(frame - 1);
            final ShowcaseCamera.Pose after = orbit.atFrame(frame);
            final String at = "frame " + frame;
            assertEquals(YAW_STEP, angleBetween(before.yaw(), after.yaw()), EPSILON, at);
            assertEquals(0.0D, after.pitch() - before.pitch(), EPSILON, at);
            assertEquals(0.0D, after.y() - before.y(), EPSILON, at);
        }
    }

    @Example
    void ceilingAndTerrainLimitHeightWithoutLosingTheCentre() {
        final CameraPlan.Plan low = CameraPlan.Plan.of(0, 100, 0, 80, 5.5D, 110.0D, 0.0D);
        final CameraPlan.Plan raised = CameraPlan.Plan.of(0, 100, 0, 80, 150.0D, 200.0D, 0.0D);
        final CameraPlan.Plan[] plans = {low, raised};
        final double[] heights = {110.0D, 150.0D};
        for (int index = 0; index < plans.length; index++) {
            for (int frame = 0; frame <= CameraPlan.SHOT_FRAMES; frame++) {
                final ShowcaseCamera.Pose pose = plans[index].at(frame);
                assertEquals(heights[index], pose.y(), EPSILON);
                assertEquals(
                        100.0D, pose.y() - 80.0D * Math.tan(Math.toRadians(pose.pitch())), 1.0E-4D);
            }
        }
    }

    @Example
    void invalidFramingInputsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> CameraPlan.framingRadius(0, 0.5D));
        assertThrows(
                IllegalArgumentException.class, () -> CameraPlan.framingRadius(Double.NaN, 0.5D));
        assertThrows(IllegalArgumentException.class, () -> CameraPlan.framingRadius(1, 0));
        assertThrows(
                IllegalArgumentException.class, () -> CameraPlan.framingRadius(1, Math.PI / 2.0D));
        assertThrows(IllegalArgumentException.class, () -> CameraPlan.framingRadius(1, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> CameraPlan.Plan.of(0, 0, 0, 1, 2, 1, 0));
        assertThrows(
                IllegalArgumentException.class,
                () -> CameraPlan.Plan.of(0, 0, 0, 1, Double.NaN, 1, 0));
        assertThrows(
                IllegalArgumentException.class,
                () -> CameraPlan.Plan.of(0, 0, 0, 1, 0, Double.NaN, 0));
    }

    @Example
    void framingRadiusUsesTheSphereTangentRatherThanItsCentrePlane() {
        assertEquals(20.0D, CameraPlan.framingRadius(10.0D, Math.PI / 6.0D), EPSILON);
    }

    @Example
    void everyCornerOfTallAndWideBoxesProjectsInsideTheFieldEveryFrame() {
        final double[][] halfExtents = {{4, 80, 7}, {90, 5, 12}, {20, 30, 40}};
        final double[] halfFovs = {Math.toRadians(18), Math.toRadians(35)};
        final double[][] heightLimits = {{-100, 300}, {-100, 60}, {160, 300}};
        for (double[] box : halfExtents) {
            final double sphereRadius =
                    Math.sqrt(box[0] * box[0] + box[1] * box[1] + box[2] * box[2]);
            for (double halfFov : halfFovs) {
                final double radius = CameraPlan.framingRadius(sphereRadius, halfFov);
                for (double[] limits : heightLimits) {
                    final CameraPlan.Plan plan =
                            CameraPlan.Plan.of(
                                    CENTRE_X, CENTRE_Y, CENTRE_Z, radius, limits[0], limits[1],
                                    0.7D);
                    for (int frame = 0; frame <= CameraPlan.SHOT_FRAMES; frame++) {
                        final ShowcaseCamera.Pose pose = plan.at(frame);
                        for (int sx = -1; sx <= 1; sx += 2) {
                            for (int sy = -1; sy <= 1; sy += 2) {
                                for (int sz = -1; sz <= 1; sz += 2) {
                                    assertProjectsInside(
                                            pose,
                                            CENTRE_X + sx * box[0],
                                            CENTRE_Y + sy * box[1],
                                            CENTRE_Z + sz * box[2],
                                            halfFov);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static void assertProjectsInside(
            final ShowcaseCamera.Pose pose,
            final double x,
            final double y,
            final double z,
            final double halfFov) {
        final double yaw = Math.toRadians(pose.yaw());
        final double pitch = Math.toRadians(pose.pitch());
        final double dx = x - pose.x();
        final double dy = y - pose.y();
        final double dz = z - pose.z();
        final double depth =
                -dx * Math.sin(yaw) * Math.cos(pitch)
                        - dy * Math.sin(pitch)
                        + dz * Math.cos(yaw) * Math.cos(pitch);
        final double horizontal = dx * Math.cos(yaw) + dz * Math.sin(yaw);
        final double vertical =
                -dx * Math.sin(yaw) * Math.sin(pitch)
                        + dy * Math.cos(pitch)
                        + dz * Math.cos(yaw) * Math.sin(pitch);
        assertTrue(depth > 0.0D);
        assertTrue(Math.abs(horizontal / depth) <= Math.tan(halfFov) + EPSILON);
        assertTrue(Math.abs(vertical / depth) <= Math.tan(halfFov) + EPSILON);
    }
}
