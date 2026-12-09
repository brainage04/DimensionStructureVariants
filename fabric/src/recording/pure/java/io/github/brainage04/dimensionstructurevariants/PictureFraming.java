package io.github.brainage04.dimensionstructurevariants;

import java.util.ArrayList;
import java.util.List;

/**
 * Places the camera of a still picture so a set of points (the corners of the chunks that hold the
 * structure, from the ground's edge to the structure's top) fills as much of the image as possible
 * with none of it cut off, looking down at a given elevation. For each candidate direction around
 * the points the position that keeps every point inside the view and as far forward as possible is
 * solved exactly (a small linear programme over the position), and the candidate whose camera ends
 * up closest to the points' centre wins.
 */
public final class PictureFraming {
    /**
     * The first direction tried around the points, in degrees. A picture is rotated 45 degrees: its
     * view runs along a diagonal of the world's grid, never along an axis.
     */
    public static final double FIRST_AZIMUTH_DEGREES = 45.0D;

    /** Between two directions tried, in degrees: the four diagonals. */
    public static final double AZIMUTH_STEP_DEGREES = 90.0D;

    /** How far a drawn camera may be from the asked direction, in degrees. */
    public static final double DRAWN_TOLERANCE_DEGREES = 0.1D;

    /** The least depth in front of the camera any point may have, in blocks. */
    public static final double MIN_DEPTH_BLOCKS = 10.0D;

    /**
     * The least distance, along the horizontal direction the camera looks, between the camera and
     * every point. The renderer draws no section of the column the camera hangs over (a camera
     * above the loaded ground shows the ground from the next chunk on), so the camera stays
     * outside.
     */
    public static final double MIN_AHEAD_BLOCKS = 16.0D;

    private static final double FULL_TURN_DEGREES = 360.0D;
    private static final double QUARTER_TURN_DEGREES = 90.0D;
    private static final double TURN_SCALE = 1000.0D;

    private PictureFraming() {}

    /** A point in block coordinates. */
    public record Point(double x, double y, double z) {}

    /** The eight corners of a box; the maxima are the far edges of the last block. */
    public static List<Point> corners(
            double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        List<Point> result = new ArrayList<>();
        for (double y : new double[] {minY, maxY}) {
            for (double z : new double[] {minZ, maxZ}) {
                for (double x : new double[] {minX, maxX}) {
                    result.add(new Point(x, y, z));
                }
            }
        }
        return result;
    }

    /**
     * The camera and what it sees.
     *
     * @param pose where the camera stands and looks
     * @param elevationDegrees degrees the camera looks down
     * @param azimuthDegrees the horizontal direction the camera looks along, 0 being +x and 90 +z
     */
    public record Framing(
            ShowcaseCamera.Pose pose, double elevationDegrees, double azimuthDegrees) {}

    /**
     * @param verticalFovDegrees the vertical field of view the client draws
     * @param aspect image width over height
     * @param margin share of the half-view left empty at each edge, such as 0.02
     * @param elevationDegrees how steeply the camera looks down, in degrees below the horizon
     */
    public static Framing frame(
            List<Point> points,
            double verticalFovDegrees,
            double aspect,
            double margin,
            double elevationDegrees) {
        if (points.isEmpty()
                || !(verticalFovDegrees > 0.0D && verticalFovDegrees < 180.0D)
                || !(aspect > 0.0D)
                || !(margin >= 0.0D && margin < 1.0D)
                || !(elevationDegrees > 0.0D && elevationDegrees < QUARTER_TURN_DEGREES)) {
            throw new IllegalArgumentException(
                    "Points, field of view, aspect, margin and elevation must be given and in range");
        }
        double closest = Double.POSITIVE_INFINITY;
        Framing best = null;
        for (Framing framing :
                diagonals(points, verticalFovDegrees, aspect, margin, elevationDegrees)) {
            double distance = distance(points, framing);
            if (distance < closest) {
                closest = distance;
                best = framing;
            }
        }
        return best;
    }

    /**
     * The framing along each of the four diagonals, starting at {@link #FIRST_AZIMUTH_DEGREES}, in
     * the order of their azimuths.
     */
    public static List<Framing> diagonals(
            List<Point> points,
            double verticalFovDegrees,
            double aspect,
            double margin,
            double elevationDegrees) {
        List<Framing> result = new ArrayList<>();
        for (double azimuth = FIRST_AZIMUTH_DEGREES;
                azimuth < FULL_TURN_DEGREES;
                azimuth += AZIMUTH_STEP_DEGREES) {
            result.add(
                    frameAlong(
                            points, verticalFovDegrees, aspect, margin, elevationDegrees, azimuth));
        }
        return result;
    }

    /** The framing that looks along {@code azimuthDegrees}, which must be a diagonal. */
    public static Framing frameAlong(
            List<Point> points,
            double verticalFovDegrees,
            double aspect,
            double margin,
            double elevationDegrees,
            double azimuthDegrees) {
        if (points.isEmpty()
                || !(verticalFovDegrees > 0.0D && verticalFovDegrees < 180.0D)
                || !(aspect > 0.0D)
                || !(margin >= 0.0D && margin < 1.0D)
                || !(elevationDegrees > 0.0D && elevationDegrees < QUARTER_TURN_DEGREES)) {
            throw new IllegalArgumentException(
                    "Points, field of view, aspect, margin and elevation must be given and in range");
        }
        if (Math.abs(
                        Math.floorMod(
                                                Math.round(azimuthDegrees * TURN_SCALE),
                                                Math.round(AZIMUTH_STEP_DEGREES * TURN_SCALE))
                                        / TURN_SCALE
                                - FIRST_AZIMUTH_DEGREES)
                > DRAWN_TOLERANCE_DEGREES) {
            throw new IllegalArgumentException(
                    "A picture looks along a diagonal, not along " + azimuthDegrees);
        }
        double tanV = Math.tan(Math.toRadians(verticalFovDegrees) / 2.0D) * (1.0D - margin);
        double tanH = tanV * aspect;
        double[] centre = centre(points);
        double[][] basis = basis(azimuthDegrees, elevationDegrees);
        double[] solved = solve(points, centre, basis, tanH, tanV);
        return new Framing(
                poseOf(centre, basis, solved, azimuthDegrees, elevationDegrees),
                elevationDegrees,
                azimuthDegrees);
    }

    /**
     * The share of the image's width or height (the larger) that the box of the points covers when
     * seen from {@code pose}, 1 meaning edge to edge. Points behind the camera give 0.
     */
    public static double coverage(
            List<Point> points,
            ShowcaseCamera.Pose pose,
            double verticalFovDegrees,
            double aspect) {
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
        double tanV = Math.tan(Math.toRadians(verticalFovDegrees) / 2.0D);
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (Point p : points) {
            double dx = p.x() - pose.x();
            double dy = p.y() - pose.y();
            double dz = p.z() - pose.z();
            double depth = dx * forward[0] + dy * forward[1] + dz * forward[2];
            if (depth <= 0.0D) return 0.0D;
            double screenX =
                    (dx * right[0] + dy * right[1] + dz * right[2]) / depth / (tanV * aspect);
            double screenY = (dx * up[0] + dy * up[1] + dz * up[2]) / depth / tanV;
            minX = Math.min(minX, screenX);
            maxX = Math.max(maxX, screenX);
            minY = Math.min(minY, screenY);
            maxY = Math.max(maxY, screenY);
        }
        return Math.max(maxX - minX, maxY - minY) / 2.0D;
    }

    private static double distance(List<Point> points, Framing framing) {
        double[] centre = centre(points);
        ShowcaseCamera.Pose pose = framing.pose();
        return Math.sqrt(
                Math.pow(pose.x() - centre[0], 2)
                        + Math.pow(pose.y() - centre[1], 2)
                        + Math.pow(pose.z() - centre[2], 2));
    }

    /**
     * Fails unless a camera that looks along {@code yawDegrees} (Minecraft's yaw, 0 along +z) and
     * down by {@code pitchDegrees} is rotated 45 degrees (a diagonal view) and looks down by {@code
     * elevationDegrees}.
     */
    public static void requireDiagonalView(
            double yawDegrees, double pitchDegrees, double elevationDegrees) {
        double turn =
                Math.floorMod(
                                Math.round(yawDegrees * TURN_SCALE),
                                Math.round(QUARTER_TURN_DEGREES * TURN_SCALE))
                        / TURN_SCALE;
        if (Math.abs(turn - QUARTER_TURN_DEGREES / 2.0D) > DRAWN_TOLERANCE_DEGREES) {
            throw new IllegalStateException(
                    "The picture camera looks along yaw "
                            + yawDegrees
                            + ", not along a diagonal (45 degrees from the grid)");
        }
        if (Math.abs(pitchDegrees - elevationDegrees) > DRAWN_TOLERANCE_DEGREES) {
            throw new IllegalStateException(
                    "The picture camera looks down by "
                            + pitchDegrees
                            + ", not "
                            + elevationDegrees
                            + " degrees");
        }
    }

    /** The middle of the points' bounding box. */
    private static double[] centre(List<Point> points) {
        double[] low = {
            Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY
        };
        double[] high = {
            Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY
        };
        for (Point p : points) {
            low[0] = Math.min(low[0], p.x());
            low[1] = Math.min(low[1], p.y());
            low[2] = Math.min(low[2], p.z());
            high[0] = Math.max(high[0], p.x());
            high[1] = Math.max(high[1], p.y());
            high[2] = Math.max(high[2], p.z());
        }
        return new double[] {
            (low[0] + high[0]) / 2.0D, (low[1] + high[1]) / 2.0D, (low[2] + high[2]) / 2.0D
        };
    }

    /**
     * The unit vectors {@code {right, up, forward}} of a camera looking down at {@code elevation}.
     */
    private static double[][] basis(double azimuth, double elevation) {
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
        return new double[][] {right, up, forward};
    }

    private static double dot(double[] a, double x, double y, double z) {
        return a[0] * x + a[1] * y + a[2] * z;
    }

    /**
     * {@code {a, b, t}}: the camera at the centre plus {@code a} along right, {@code b} along up
     * and {@code t} along forward, with {@code t} as large as the points allow.
     */
    private static double[] solve(
            List<Point> points, double[] centre, double[][] basis, double tanH, double tanV) {
        int count = points.size();
        double[][] q = new double[count][];
        for (int i = 0; i < count; i++) {
            Point p = points.get(i);
            double dx = p.x() - centre[0];
            double dy = p.y() - centre[1];
            double dz = p.z() - centre[2];
            q[i] =
                    new double[] {
                        dot(basis[0], dx, dy, dz),
                        dot(basis[1], dx, dy, dz),
                        dot(basis[2], dx, dy, dz)
                    };
        }
        double t = Double.POSITIVE_INFINITY;
        for (int i = 0; i < count; i++) {
            t = Math.min(t, q[i][2] - MIN_DEPTH_BLOCKS);
            for (int j = i; j < count; j++) {
                double depth = (q[i][2] + q[j][2]) / 2.0D;
                double sideways = Math.abs(q[i][0] - q[j][0]) / (2.0D * tanH);
                double vertical = Math.abs(q[i][1] - q[j][1]) / (2.0D * tanV);
                t = Math.min(t, depth - Math.max(sideways, vertical));
            }
        }
        double rightLow = Double.NEGATIVE_INFINITY;
        double rightHigh = Double.POSITIVE_INFINITY;
        double upLow = Double.NEGATIVE_INFINITY;
        double upHigh = Double.POSITIVE_INFINITY;
        for (double[] point : q) {
            double depth = point[2] - t;
            rightLow = Math.max(rightLow, point[0] - tanH * depth);
            rightHigh = Math.min(rightHigh, point[0] + tanH * depth);
            upLow = Math.max(upLow, point[1] - tanV * depth);
            upHigh = Math.min(upHigh, point[1] + tanV * depth);
        }
        double a = (rightLow + rightHigh) / 2.0D;
        double b = (upLow + upHigh) / 2.0D;
        double horizontal = Math.hypot(basis[2][0], basis[2][2]);
        double sinPitch = -basis[2][1];
        double nearest = Double.POSITIVE_INFINITY;
        for (Point p : points) {
            double ahead =
                    ((p.x() - centre[0]) * basis[2][0] + (p.z() - centre[2]) * basis[2][2])
                                    / horizontal
                            - b * sinPitch
                            - t * horizontal;
            nearest = Math.min(nearest, ahead);
        }
        if (nearest < MIN_AHEAD_BLOCKS) t -= (MIN_AHEAD_BLOCKS - nearest) / horizontal;
        return new double[] {a, b, t};
    }

    private static ShowcaseCamera.Pose poseOf(
            double[] centre, double[][] basis, double[] solved, double azimuth, double elevation) {
        double[] position = centre.clone();
        for (int axis = 0; axis < solved.length; axis++) {
            for (int component = 0; component < position.length; component++) {
                position[component] += solved[axis] * basis[axis][component];
            }
        }
        float yaw = (float) (azimuth - 90.0D);
        return new ShowcaseCamera.Pose(
                position[0], position[1], position[2], yaw, (float) elevation);
    }
}
