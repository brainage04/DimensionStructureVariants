package io.github.brainage04.dimensionstructurevariants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.jqwik.api.Example;

class PictureFramingTest {
    private static final double FOV = 70.0D;
    private static final double ASPECT = 16.0D / 9.0D;
    private static final double MARGIN = 0.02D;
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

    private static double[] extent(PictureFraming.Box box, ShowcaseCamera.Pose pose) {
        double maxX = 0.0D;
        double maxY = 0.0D;
        double minDepth = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            double[] p =
                    project(
                            pose,
                            (i & 1) == 0 ? box.minX() : box.maxX(),
                            (i & 2) == 0 ? box.minY() : box.maxY(),
                            (i & 4) == 0 ? box.minZ() : box.maxZ());
            maxX = Math.max(maxX, Math.abs(p[0]));
            maxY = Math.max(maxY, Math.abs(p[1]));
            minDepth = Math.min(minDepth, p[2]);
        }
        return new double[] {maxX, maxY, minDepth};
    }

    @Example
    void everyCornerIsInsideTheMarginAndOneEdgeTouchesIt() {
        PictureFraming.Box[] boxes = {
            new PictureFraming.Box(1024, 120, -512, 1184, 200, -352),
            new PictureFraming.Box(-300, 60, 40, 20, 140, 120),
            new PictureFraming.Box(0, 0, 0, 144, 30, 144),
        };
        for (PictureFraming.Box box : boxes) {
            ShowcaseCamera.Pose pose = PictureFraming.frame(box, FOV, ASPECT, MARGIN).pose();
            double[] extent = extent(box, pose);
            double limit = 1.0D - MARGIN;
            assertTrue(extent[2] > 0.0D, "the box is in front of the camera");
            assertTrue(extent[0] <= limit + EPSILON, "inside horizontally: " + extent[0]);
            assertTrue(extent[1] <= limit + EPSILON, "inside vertically: " + extent[1]);
            assertEquals(limit, Math.max(extent[0], extent[1]), EPSILON, "the box fills the view");
        }
    }

    @Example
    void aWideBoxIsViewedAcrossItsLongSide() {
        PictureFraming.Box box = new PictureFraming.Box(0, 0, 0, 320, 20, 40);
        PictureFraming.Framing framing = PictureFraming.frame(box, FOV, ASPECT, MARGIN);
        double[] extent = extent(box, framing.pose());
        assertTrue(extent[0] > 0.9D, "the long side spans the width: " + extent[0]);
    }

    @Example
    void aBadFieldOfViewIsRefused() {
        PictureFraming.Box box = new PictureFraming.Box(0, 0, 0, 16, 16, 16);
        assertThrows(IllegalArgumentException.class, () -> PictureFraming.frame(box, 0.0D, ASPECT, MARGIN));
        assertThrows(IllegalArgumentException.class, () -> PictureFraming.frame(box, FOV, ASPECT, 1.0D));
    }
}
