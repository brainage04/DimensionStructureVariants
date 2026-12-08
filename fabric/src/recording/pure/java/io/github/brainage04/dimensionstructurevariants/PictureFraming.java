package io.github.brainage04.dimensionstructurevariants;

/**
 * Places the camera of a still picture so a box of loaded chunks fills as much of the image as
 * possible with none of it cut off. The camera looks along a fixed direction; for each candidate
 * direction the closest position that keeps all eight corners of the box inside the view is solved
 * exactly (a small linear programme over the position), and the candidate that lets the camera
 * come closest wins.
 */
public final class PictureFraming {
    /** The shortest elevation tried, in degrees above the horizon. */
    public static final double MIN_ELEVATION_DEGREES = 15.0D;

    /** The steepest elevation tried, in degrees above the horizon. */
    public static final double MAX_ELEVATION_DEGREES = 60.0D;

    public static final double ELEVATION_STEP_DEGREES = 1.0D;

    /** Directions tried around the box, in degrees. */
    public static final double AZIMUTH_STEP_DEGREES = 45.0D;

    private static final double FULL_TURN_DEGREES = 360.0D;
    private static final int CORNERS = 8;

    private PictureFraming() {}

    /** A box in block coordinates; the maxima are the far edges of the last block. */
    public record Box(
            double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double centreX() {
            return (minX + maxX) / 2.0D;
        }

        double centreY() {
            return (minY + maxY) / 2.0D;
        }

        double centreZ() {
            return (minZ + maxZ) / 2.0D;
        }
    }

    /**
     * The camera and what it sees.
     *
     * @param pose where the camera stands and looks
     * @param elevationDegrees degrees the camera looks down
     * @param azimuthDegrees the horizontal direction the camera looks along, 0 being +x and 90 +z
     */
    public record Framing(ShowcaseCamera.Pose pose, double elevationDegrees, double azimuthDegrees) {}

    /**
     * @param verticalFovDegrees the vertical field of view the client draws
     * @param aspect image width over height
     * @param margin share of the half-view left empty at each edge, such as 0.02
     */
    public static Framing frame(Box box, double verticalFovDegrees, double aspect, double margin) {
        if (!(verticalFovDegrees > 0.0D && verticalFovDegrees < 180.0D)
                || !(aspect > 0.0D)
                || !(margin >= 0.0D && margin < 1.0D)) {
            throw new IllegalArgumentException(
                    "Field of view, aspect and margin must be positive and in range");
        }
        double tanV = Math.tan(Math.toRadians(verticalFovDegrees) / 2.0D) * (1.0D - margin);
        double tanH = tanV * aspect;
        double bestBack = Double.NEGATIVE_INFINITY;
        Framing best = null;
        for (double azimuth = 0.0D;
                azimuth < FULL_TURN_DEGREES;
                azimuth += AZIMUTH_STEP_DEGREES) {
            for (double elevation = MIN_ELEVATION_DEGREES;
                    elevation <= MAX_ELEVATION_DEGREES;
                    elevation += ELEVATION_STEP_DEGREES) {
                double[] solved = solve(box, azimuth, elevation, tanH, tanV);
                if (solved[0] > bestBack) {
                    bestBack = solved[0];
                    best = new Framing(poseOf(box, azimuth, elevation, solved), elevation, azimuth);
                }
            }
        }
        return best;
    }

    /** The camera-space coordinates of the box's corners from its centre: right, up, forward. */
    private static double[][] corners(Box box, double azimuth, double elevation) {
        double theta = Math.toRadians(azimuth);
        double pitch = Math.toRadians(elevation);
        double[] forward = {
            Math.cos(theta) * Math.cos(pitch), -Math.sin(pitch), Math.sin(theta) * Math.cos(pitch)
        };
        double[] right = {-Math.sin(theta), 0.0D, Math.cos(theta)};
        double[] up = {
            right[1] * forward[2] - right[2] * forward[1],
            right[2] * forward[0] - right[0] * forward[2],
            right[0] * forward[1] - right[1] * forward[0]
        };
        double[][] result = new double[CORNERS][];
        for (int i = 0; i < CORNERS; i++) {
            double dx = ((i & 1) == 0 ? box.minX() : box.maxX()) - box.centreX();
            double dy = ((i & 2) == 0 ? box.minY() : box.maxY()) - box.centreY();
            double dz = ((i & 4) == 0 ? box.minZ() : box.maxZ()) - box.centreZ();
            result[i] =
                    new double[] {
                        dx * right[0] + dy * right[1] + dz * right[2],
                        dx * up[0] + dy * up[1] + dz * up[2],
                        dx * forward[0] + dy * forward[1] + dz * forward[2]
                    };
        }
        return result;
    }

    /**
     * {@code {t, a, b}}: the camera at the box centre plus {@code a} along right, {@code b} along
     * up and {@code t} along forward, with {@code t} as large as the corners allow.
     */
    private static double[] solve(Box box, double azimuth, double elevation, double tanH, double tanV) {
        double[][] q = corners(box, azimuth, elevation);
        double t = Double.POSITIVE_INFINITY;
        for (int i = 0; i < CORNERS; i++) {
            for (int j = i; j < CORNERS; j++) {
                double depth = (q[i][2] + q[j][2]) / 2.0D;
                t = Math.min(t, depth - (q[i][0] - q[j][0]) / (2.0D * tanH));
                t = Math.min(t, depth - (q[i][1] - q[j][1]) / (2.0D * tanV));
                t = Math.min(t, depth - (q[j][0] - q[i][0]) / (2.0D * tanH));
                t = Math.min(t, depth - (q[j][1] - q[i][1]) / (2.0D * tanV));
            }
        }
        double rightLow = Double.NEGATIVE_INFINITY;
        double rightHigh = Double.POSITIVE_INFINITY;
        double upLow = Double.NEGATIVE_INFINITY;
        double upHigh = Double.POSITIVE_INFINITY;
        for (double[] corner : q) {
            double depth = corner[2] - t;
            rightLow = Math.max(rightLow, corner[0] - tanH * depth);
            rightHigh = Math.min(rightHigh, corner[0] + tanH * depth);
            upLow = Math.max(upLow, corner[1] - tanV * depth);
            upHigh = Math.min(upHigh, corner[1] + tanV * depth);
        }
        return new double[] {t, (rightLow + rightHigh) / 2.0D, (upLow + upHigh) / 2.0D};
    }

    private static ShowcaseCamera.Pose poseOf(
            Box box, double azimuth, double elevation, double[] solved) {
        double theta = Math.toRadians(azimuth);
        double pitch = Math.toRadians(elevation);
        double[] forward = {
            Math.cos(theta) * Math.cos(pitch), -Math.sin(pitch), Math.sin(theta) * Math.cos(pitch)
        };
        double[] right = {-Math.sin(theta), 0.0D, Math.cos(theta)};
        double[] up = {
            right[1] * forward[2] - right[2] * forward[1],
            right[2] * forward[0] - right[0] * forward[2],
            right[0] * forward[1] - right[1] * forward[0]
        };
        double x = box.centreX() + solved[1] * right[0] + solved[2] * up[0] + solved[0] * forward[0];
        double y = box.centreY() + solved[1] * right[1] + solved[2] * up[1] + solved[0] * forward[1];
        double z = box.centreZ() + solved[1] * right[2] + solved[2] * up[2] + solved[0] * forward[2];
        float yaw = (float) (azimuth - 90.0D);
        return new ShowcaseCamera.Pose(x, y, z, yaw, (float) elevation);
    }
}
