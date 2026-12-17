package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        assertEquals(yaw, pose.yaw(), 1.0E-4D);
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
    void theOrbitMakesAQuarterTurnInTwoSeconds() {
        final ShowcaseCamera.Orbit orbit = orbit();
        assertEquals(2, CameraPlan.SHOT_SECONDS);
        assertEquals(120, CameraPlan.SHOT_FRAMES);
        assertEquals(60, CameraPlan.PALETTE_FRAME);
        assertEquals(60, CameraPlan.STATE_FRAMES);
        assertEquals(52, CameraPlan.STATE_END_MARKER_FRAME);
        assertPose(orbit.atFrame(0), CENTRE_X + RADIUS, CENTRE_Z, 90.0D);
        assertPose(
                orbit.atFrame(60),
                CENTRE_X + RADIUS * Math.cos(Math.PI / 4.0D),
                CENTRE_Z + RADIUS * Math.sin(Math.PI / 4.0D),
                -225.0D);
        assertPose(orbit.atFrame(120), CENTRE_X, CENTRE_Z + RADIUS, -180.0D);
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
    void aFitUsesTheWideHorizontalFieldAndStaysCloserThanTheBoundingSphere() {
        final double halfX = 120.0D;
        final double halfY = 10.0D;
        final double halfZ = 60.0D;
        final CameraPlan.Framing framing =
                CameraPlan.Framing.of(Math.toRadians(43.0D), 16.0D / 9.0D, 0.92D);
        final double fitted =
                CameraPlan.fitRadius(
                        0.0D, 70.0D, 0.0D, halfX, halfY, halfZ, 55.0D, 300.0D, 0.0D, framing);
        final CameraPlan.Plan plan =
                CameraPlan.Plan.of(0.0D, 70.0D, 0.0D, fitted, 55.0D, 300.0D, 0.0D);
        assertTrue(CameraPlan.fits(plan, halfX, halfY, halfZ, framing));
        final double sphere =
                Math.sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ)
                        / Math.sin(Math.toRadians(43.0D));
        assertTrue(fitted < sphere * 0.93D, fitted + " vs sphere " + sphere);
    }

    @Example
    void framingRadiusUsesTheSphereTangentRatherThanItsCentrePlane() {
        assertEquals(20.0D, CameraPlan.framingRadius(10.0D, Math.PI / 6.0D), EPSILON);
    }

    @Example
    void everyCornerOfTallAndWideBoxesProjectsInsideTheFieldEveryFrame() {
        final double[][] halfExtents = {{4, 80, 7}, {90, 5, 12}, {20, 30, 40}};
        final double[] halfFovs = {Math.toRadians(18), Math.toRadians(35)};
        final double aspect = 16.0D / 9.0D;
        for (double[] box : halfExtents) {
            for (double halfFov : halfFovs) {
                final CameraPlan.Framing framing =
                        CameraPlan.Framing.of(halfFov, aspect, CameraPlan.FRAMING_MARGIN);
                final double radius =
                        CameraPlan.fitRadius(
                                CENTRE_X,
                                CENTRE_Y,
                                CENTRE_Z,
                                box[0],
                                box[1],
                                box[2],
                                CENTRE_Y - 100.0D,
                                CENTRE_Y + 250.0D,
                                0.7D,
                                framing);
                final CameraPlan.Plan plan =
                        CameraPlan.Plan.of(
                                CENTRE_X,
                                CENTRE_Y,
                                CENTRE_Z,
                                radius,
                                CENTRE_Y - 100.0D,
                                CENTRE_Y + 250.0D,
                                0.7D);
                assertTrue(CameraPlan.fits(plan, box[0], box[1], box[2], framing));
                assertFalse(
                        CameraPlan.fits(
                                CameraPlan.Plan.of(
                                        CENTRE_X,
                                        CENTRE_Y,
                                        CENTRE_Z,
                                        radius * 0.5D,
                                        CENTRE_Y - 100.0D,
                                        CENTRE_Y + 250.0D,
                                        0.7D),
                                box[0],
                                box[1],
                                box[2],
                                framing));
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
