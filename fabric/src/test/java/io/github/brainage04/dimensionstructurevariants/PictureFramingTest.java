package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.jqwik.api.Example;

class PictureFramingTest {
    private static final double FOV = 70.0D;
    private static final double ASPECT = 16.0D / 9.0D;
    private static final double MARGIN = 0.02D;
    private static final double ELEVATION = 45.0D;
    private static final double EPSILON = 1.0E-6D;

    private static double[] project(ShowcaseCamera.Pose pose, double x, double y, double z) {
        double yaw = Math.toRadians(pose.yaw());
        double pitch = Math.toRadians(pose.pitch());
        double[] forward = {
            -Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)
        };
        double[] right = {-Math.cos(yaw), 0.0D, -Math.sin(yaw)};
        double[] up = {
            right[1] * forward[2] - right[2] * forward[1],
            right[2] * forward[0] - right[0] * forward[2],
            right[0] * forward[1] - right[1] * forward[0]
        };
        double dx = x - pose.x();
        double dy = y - pose.y();
        double dz = z - pose.z();
        double depth = dx * forward[0] + dy * forward[1] + dz * forward[2];
        double tanV = Math.tan(Math.toRadians(FOV) / 2.0D);
        double screenX = (dx * right[0] + dy * right[1] + dz * right[2]) / depth / (tanV * ASPECT);
        double screenY = (dx * up[0] + dy * up[1] + dz * up[2]) / depth / tanV;
        return new double[] {screenX, screenY, depth};
    }

    private static double[] extent(
            java.util.List<PictureFraming.Point> points, ShowcaseCamera.Pose pose) {
        double maxX = 0.0D;
        double maxY = 0.0D;
        double minDepth = Double.POSITIVE_INFINITY;
        for (PictureFraming.Point point : points) {
            double[] p = project(pose, point.x(), point.y(), point.z());
            maxX = Math.max(maxX, Math.abs(p[0]));
            maxY = Math.max(maxY, Math.abs(p[1]));
            minDepth = Math.min(minDepth, p[2]);
        }
        return new double[] {maxX, maxY, minDepth};
    }

    /** A flat plate with a structure standing on it, like a stage. */
    private static java.util.List<PictureFraming.Point> stage(
            double x, double z, double width, double depth, double height) {
        java.util.List<PictureFraming.Point> points =
                new java.util.ArrayList<>(
                        PictureFraming.corners(x, 60, z, x + width, 66, z + depth));
        points.addAll(
                PictureFraming.corners(
                        x + width / 4,
                        66,
                        z + depth / 4,
                        x + width * 3 / 4,
                        66 + height,
                        z + depth * 3 / 4));
        return points;
    }

    @Example
    void everyPointIsInsideTheMarginAndOneEdgeTouchesIt() {
        java.util.List<java.util.List<PictureFraming.Point>> sets =
                java.util.List.of(
                        stage(1024, -512, 160, 160, 80),
                        stage(-300, 40, 320, 80, 40),
                        stage(0, 0, 144, 288, 30));
        for (java.util.List<PictureFraming.Point> points : sets) {
            ShowcaseCamera.Pose pose =
                    PictureFraming.frame(points, FOV, ASPECT, MARGIN, ELEVATION).pose();
            double[] extent = extent(points, pose);
            double limit = 1.0D - MARGIN;
            assertTrue(
                    extent[2] >= PictureFraming.MIN_DEPTH_BLOCKS - EPSILON,
                    "the points are in front of the camera: " + extent[2]);
            assertTrue(extent[0] <= limit + EPSILON, "inside horizontally: " + extent[0]);
            assertTrue(extent[1] <= limit + EPSILON, "inside vertically: " + extent[1]);
            assertTrue(
                    Math.max(extent[0], extent[1]) > limit - 0.05D,
                    "the points fill the view: " + extent[0] + ", " + extent[1]);
        }
    }

    @Example
    void theCameraStaysOutsideTheLoadedGround() {
        java.util.List<PictureFraming.Point> points = stage(0, 0, 240, 288, 30);
        PictureFraming.Framing framing =
                PictureFraming.frame(points, FOV, ASPECT, MARGIN, ELEVATION);
        double yaw = Math.toRadians(framing.pose().yaw());
        for (PictureFraming.Point point : points) {
            double ahead =
                    (point.x() - framing.pose().x()) * -Math.sin(yaw)
                            + (point.z() - framing.pose().z()) * Math.cos(yaw);
            assertTrue(
                    ahead >= PictureFraming.MIN_AHEAD_BLOCKS - EPSILON,
                    "a point is " + ahead + " blocks ahead of the camera");
        }
    }

    @Example
    void everyPictureIsRotatedFortyFiveDegrees() {
        java.util.List<java.util.List<PictureFraming.Point>> sets =
                java.util.List.of(
                        stage(0, 0, 320, 40, 10),
                        stage(-300, 40, 40, 320, 40),
                        stage(0, 0, 16, 16, 16));
        for (java.util.List<PictureFraming.Point> points : sets) {
            PictureFraming.Framing framing =
                    PictureFraming.frame(points, FOV, ASPECT, MARGIN, ELEVATION);
            assertEquals(45.0D, framing.azimuthDegrees() % 90.0D, EPSILON);
            PictureFraming.requireDiagonalView(
                    framing.pose().yaw(), framing.pose().pitch(), ELEVATION);
        }
    }

    @Example
    void everyDiagonalCanBeFramedAndAnAxisCannot() {
        java.util.List<PictureFraming.Point> points = stage(0, 0, 100, 100, 30);
        java.util.List<PictureFraming.Framing> all =
                PictureFraming.diagonals(points, FOV, ASPECT, MARGIN, ELEVATION);
        assertEquals(
                java.util.List.of(45.0D, 135.0D, 225.0D, 315.0D),
                all.stream().map(PictureFraming.Framing::azimuthDegrees).toList());
        PictureFraming.Framing along =
                PictureFraming.frameAlong(points, FOV, ASPECT, MARGIN, ELEVATION, 225.0D);
        assertEquals(all.get(2).pose(), along.pose());
        assertThrows(
                IllegalArgumentException.class,
                () -> PictureFraming.frameAlong(points, FOV, ASPECT, MARGIN, ELEVATION, 90.0D));
    }

    @Example
    void aTightFramingCoversTheFrameAndAFarCameraDoesNot() {
        java.util.List<PictureFraming.Point> points = stage(0, 0, 100, 100, 30);
        PictureFraming.Framing framing =
                PictureFraming.frame(points, FOV, ASPECT, MARGIN, ELEVATION);
        double covered = PictureFraming.coverage(points, framing.pose(), FOV, ASPECT);
        assertTrue(covered > 0.8D, "coverage " + covered);
        ShowcaseCamera.Pose pose = framing.pose();
        double yaw = Math.toRadians(pose.yaw());
        double pitch = Math.toRadians(pose.pitch());
        double back = 400.0D;
        ShowcaseCamera.Pose far =
                new ShowcaseCamera.Pose(
                        pose.x() + back * Math.sin(yaw) * Math.cos(pitch),
                        pose.y() + back * Math.sin(pitch),
                        pose.z() - back * Math.cos(yaw) * Math.cos(pitch),
                        pose.yaw(),
                        pose.pitch());
        assertTrue(PictureFraming.coverage(points, far, FOV, ASPECT) < 0.5D);
    }

    @Example
    void anAxisAlignedViewIsRefused() {
        assertThrows(
                IllegalStateException.class,
                () -> PictureFraming.requireDiagonalView(0.0D, ELEVATION, ELEVATION));
        assertThrows(
                IllegalStateException.class,
                () -> PictureFraming.requireDiagonalView(-90.0D, ELEVATION, ELEVATION));
        PictureFraming.requireDiagonalView(-135.0D, ELEVATION, ELEVATION);
        PictureFraming.requireDiagonalView(45.0D, ELEVATION, ELEVATION);
    }

    @Example
    void theCameraLooksDownAtTheGivenElevation() {
        PictureFraming.Framing framing =
                PictureFraming.frame(stage(0, 0, 160, 96, 40), FOV, ASPECT, MARGIN, ELEVATION);
        assertEquals(ELEVATION, framing.elevationDegrees(), EPSILON);
        assertEquals(ELEVATION, framing.pose().pitch(), EPSILON);
    }

    @Example
    void aBadFieldOfViewIsRefused() {
        java.util.List<PictureFraming.Point> points = stage(0, 0, 16, 16, 16);
        assertThrows(
                IllegalArgumentException.class,
                () -> PictureFraming.frame(points, 0.0D, ASPECT, MARGIN, ELEVATION));
        assertThrows(
                IllegalArgumentException.class,
                () -> PictureFraming.frame(points, FOV, ASPECT, 1.0D, ELEVATION));
        assertThrows(
                IllegalArgumentException.class,
                () -> PictureFraming.frame(java.util.List.of(), FOV, ASPECT, MARGIN, ELEVATION));
    }
}
