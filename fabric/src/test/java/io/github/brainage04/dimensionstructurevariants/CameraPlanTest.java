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
    void consecutiveStagesCarryTheQuarterTurnWithNoStepAtTheCut() {
        final CameraPlan.Plan first =
                CameraPlan.Plan.of(
                        0.0D, 70.0D, 0.0D, 45.0D, 65.5D, 318.0D, CameraPlan.stageStartAngle(0));
        final CameraPlan.Plan second =
                CameraPlan.Plan.of(
                        100.0D, 70.0D, 0.0D, 45.0D, 65.5D, 318.0D, CameraPlan.stageStartAngle(1));
        final double firstAngle =
                Math.toDegrees(
                        Math.atan2(
                                first.at(CameraPlan.SHOT_FRAMES - 1).z() - first.centreZ(),
                                first.at(CameraPlan.SHOT_FRAMES - 1).x() - first.centreX()));
        final double secondAngle =
                Math.toDegrees(
                        Math.atan2(
                                second.at(0).z() - second.centreZ(),
                                second.at(0).x() - second.centreX()));
        assertEquals(YAW_STEP, angleBetween(firstAngle, secondAngle), EPSILON);
        final double finalAngle =
                Math.toDegrees(
                        Math.atan2(
                                second.at(CameraPlan.SHOT_FRAMES).z() - second.centreZ(),
                                second.at(CameraPlan.SHOT_FRAMES).x() - second.centreX()));
        assertEquals(90.0D, angleBetween(secondAngle, finalAngle), 1.0E-4D);
    }

    @Example
    void anElevationOverrideRaisesTheCameraAndPitch() {
        final CameraPlan.Plan plan =
                CameraPlan.Plan.of(0.0D, 70.0D, 0.0D, 45.0D, 65.5D, 300.0D, 0.0D, 35.0D);
        assertEquals(70.0D + 45.0D * Math.tan(Math.toRadians(35.0D)), plan.startY(), EPSILON);
        assertEquals(35.0D, plan.at(0).pitch(), 1.0E-4D);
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
    void aPointCloudTighterThanItsBoundingBoxFramesCloser() {
        final CameraPlan.Framing framing =
                CameraPlan.Framing.of(Math.toRadians(43.0D), 16.0D / 9.0D, 0.92D);
        final double[] points = {-20, -10, -20, 20, -10, -20, 20, 10, 20, -20, 10, 20};
        final double cloud =
                CameraPlan.fitRadius(0.0D, 70.0D, 0.0D, points, 55.0D, 300.0D, 0.0D, framing);
        final double box =
                CameraPlan.fitRadius(
                        0.0D, 70.0D, 0.0D, 100.0D, 10.0D, 100.0D, 55.0D, 300.0D, 0.0D, framing);
        assertTrue(
                CameraPlan.fits(
                        CameraPlan.Plan.of(0.0D, 70.0D, 0.0D, cloud, 55.0D, 300.0D, 0.0D),
                        points,
                        framing));
        assertTrue(cloud < box * 0.5D, cloud + " vs box " + box);
    }

    @Example
    void everyCornerOfTallAndWideBoxesFitsEveryFrameAtClampedHeights() {
        final double[][] halfExtents = {{4, 80, 7}, {90, 5, 12}, {20, 30, 40}};
        final double[] halfFovs = {
            Math.toRadians(18.0D), Math.toRadians(43.0D), Math.toRadians(35.0D)
        };
        final double[][] heightLimits = {{-100.0D, 300.0D}, {-100.0D, 60.0D}, {160.0D, 300.0D}};
        final double[] elevations = {CameraPlan.ELEVATION_DEGREES, 35.0D};
        final double aspect = 16.0D / 9.0D;
        for (double[] box : halfExtents) {
            for (double halfFov : halfFovs) {
                final CameraPlan.Framing framing =
                        CameraPlan.Framing.of(halfFov, aspect, CameraPlan.FRAMING_MARGIN);
                final double halfHorizontal = Math.atan(Math.tan(halfFov) * aspect);
                for (double[] limits : heightLimits) {
                    for (double elevation : elevations) {
                        final double radius =
                                CameraPlan.fitRadius(
                                        CENTRE_X, CENTRE_Y, CENTRE_Z, box[0], box[1], box[2],
                                        limits[0], limits[1], 0.7D, framing, elevation);
                        final CameraPlan.Plan plan =
                                CameraPlan.Plan.of(
                                        CENTRE_X, CENTRE_Y, CENTRE_Z, radius, limits[0], limits[1],
                                        0.7D, elevation);
                        for (int frame = 0; frame < CameraPlan.SHOT_FRAMES; frame++) {
                            final ShowcaseCamera.Pose pose = plan.at(frame);
                            for (int sx = -1; sx <= 1; sx += 2) {
                                for (int sy = -1; sy <= 1; sy += 2) {
                                    for (int sz = -1; sz <= 1; sz += 2) {
                                        assertInside(
                                                "frame "
                                                        + frame
                                                        + " elevation "
                                                        + elevation
                                                        + " limits "
                                                        + limits[0]
                                                        + ".."
                                                        + limits[1],
                                                pose,
                                                CENTRE_X + sx * box[0],
                                                CENTRE_Y + sy * box[1],
                                                CENTRE_Z + sz * box[2],
                                                halfFov,
                                                halfHorizontal,
                                                CameraPlan.FRAMING_MARGIN);
                                    }
                                }
                            }
                        }
                        if (limits[0] == -100.0D
                                && limits[1] == 300.0D
                                && elevation == CameraPlan.ELEVATION_DEGREES) {
                            final CameraPlan.Plan small =
                                    CameraPlan.Plan.of(
                                            CENTRE_X,
                                            CENTRE_Y,
                                            CENTRE_Z,
                                            radius * 0.5D,
                                            limits[0],
                                            limits[1],
                                            0.7D,
                                            elevation);
                            assertFalse(
                                    allCornersInside(small, box, halfFov, halfHorizontal, 1.0D),
                                    "half the fitted radius should not contain the subject");
                        }
                    }
                }
            }
        }
    }

    private static void assertInside(
            final String context,
            final ShowcaseCamera.Pose pose,
            final double x,
            final double y,
            final double z,
            final double halfFovVertical,
            final double halfFovHorizontal,
            final double margin) {
        assertTrue(
                projectsInside(pose, x, y, z, halfFovVertical, halfFovHorizontal, margin),
                context + ": corner projects outside the framing margin");
    }

    private static boolean allCornersInside(
            final CameraPlan.Plan plan,
            final double[] box,
            final double halfFovVertical,
            final double halfFovHorizontal,
            final double margin) {
        for (int frame = 0; frame < CameraPlan.SHOT_FRAMES; frame++) {
            final ShowcaseCamera.Pose pose = plan.at(frame);
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    for (int sz = -1; sz <= 1; sz += 2) {
                        if (!projectsInside(
                                pose,
                                CENTRE_X + sx * box[0],
                                CENTRE_Y + sy * box[1],
                                CENTRE_Z + sz * box[2],
                                halfFovVertical,
                                halfFovHorizontal,
                                margin)) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    private static boolean projectsInside(
            final ShowcaseCamera.Pose pose,
            final double x,
            final double y,
            final double z,
            final double halfFovVertical,
            final double halfFovHorizontal,
            final double margin) {
        final double yaw = Math.toRadians(pose.yaw());
        final double pitch = Math.toRadians(pose.pitch());
        final double sx = Math.sin(yaw);
        final double cx = Math.cos(yaw);
        final double sy = Math.sin(pitch);
        final double cy = Math.cos(pitch);
        final double dx = x - pose.x();
        final double dy = y - pose.y();
        final double dz = z - pose.z();
        final double depth = dx * (-sx * cy) + dy * (-sy) + dz * (cx * cy);
        if (depth <= 0.0D) {
            return false;
        }
        final double horizontal = dx * cx + dz * sx;
        final double vertical = dx * (-sx * sy) + dy * cy + dz * (cx * sy);
        return Math.abs(horizontal / depth) <= Math.tan(halfFovHorizontal) * margin + 1.0E-6D
                && Math.abs(vertical / depth) <= Math.tan(halfFovVertical) * margin + 1.0E-6D;
    }

    @Example
    void invalidFramingInputsAreRejected() {
        assertThrows(
                IllegalArgumentException.class, () -> CameraPlan.halfHorizontalFov(0.5D, 0.0D));
        assertThrows(
                IllegalArgumentException.class,
                () -> CameraPlan.Framing.of(0.0D, 16.0D / 9.0D, 0.9D));
        assertThrows(IllegalArgumentException.class, () -> CameraPlan.Framing.of(0.5D, 0.0D, 0.9D));
        assertThrows(
                IllegalArgumentException.class,
                () -> CameraPlan.Framing.of(0.5D, 16.0D / 9.0D, 1.1D));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        CameraPlan.fitRadius(
                                0, 0, 0, 0, 1, 1, 2, 1, 0, CameraPlan.Framing.of(0.5, 1, 1)));
        assertThrows(IllegalArgumentException.class, () -> CameraPlan.Plan.of(0, 0, 0, 1, 2, 1, 0));
        assertThrows(
                IllegalArgumentException.class,
                () -> CameraPlan.Plan.of(0, 0, 0, 1, Double.NaN, 1, 0));
        assertThrows(
                IllegalArgumentException.class,
                () -> CameraPlan.Plan.of(0, 0, 0, 1, 0, Double.NaN, 0));
        assertThrows(
                IllegalArgumentException.class,
                () -> CameraPlan.Plan.of(0, 0, 0, 1, 0, 300, 0, 90.0D));
    }
}
