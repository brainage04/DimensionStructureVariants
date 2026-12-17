package io.github.brainage04.dimensionstructurevariants;

import java.util.function.DoublePredicate;

public final class CameraPlan {
    public static final int FRAMES_PER_SECOND = 60;

    public static final int SHOT_SECONDS = 2;

    public static final int SHOT_FRAMES = SHOT_SECONDS * FRAMES_PER_SECOND;

    public static final int PALETTE_FRAME = SHOT_FRAMES / 2;

    public static final int STATE_FRAMES = SHOT_FRAMES / 2;

    /**
     * Whole 60 fps frames kept after a stage's end marker by the stage trim (scripts/trim_stages.py
     * TRAIL 0.12).
     */
    public static final int STATE_TRAIL_FRAMES = 7;

    /**
     * Frame of a state half at which the test writes its end marker, leaving the trim seven whole
     * trail frames and producing exactly {@link #STATE_FRAMES} frames.
     */
    public static final int STATE_END_MARKER_FRAME = STATE_FRAMES - 1 - STATE_TRAIL_FRAMES;

    public static final double REVOLUTIONS = 0.25D;

    public static final double ELEVATION_DEGREES = 20.0D;

    public static final double FRAMING_MARGIN = 0.92D;

    private static final double FIT_TOLERANCE = 1.0E-6D;

    private CameraPlan() {}

    public static double stageStartAngle(final int turn) {
        return turn * 2.0D * Math.PI * REVOLUTIONS;
    }

    public static double halfHorizontalFov(final double halfFovVertical, final double aspect) {
        if (!Double.isFinite(halfFovVertical)
                || halfFovVertical <= 0.0D
                || halfFovVertical >= Math.PI / 2.0D) {
            throw new IllegalArgumentException(
                    "Half vertical FOV must be between zero and pi/2 radians");
        }
        if (!Double.isFinite(aspect) || aspect <= 0.0D) {
            throw new IllegalArgumentException("Aspect ratio must be finite and positive");
        }
        return Math.atan(Math.tan(halfFovVertical) * aspect);
    }

    public record Framing(double halfFovVertical, double halfFovHorizontal, double margin) {
        public Framing {
            if (!Double.isFinite(halfFovVertical)
                    || halfFovVertical <= 0.0D
                    || halfFovVertical >= Math.PI / 2.0D
                    || !Double.isFinite(halfFovHorizontal)
                    || halfFovHorizontal <= 0.0D
                    || halfFovHorizontal >= Math.PI / 2.0D) {
                throw new IllegalArgumentException(
                        "Half FOVs must be between zero and pi/2 radians");
            }
            if (!Double.isFinite(margin) || margin <= 0.0D || margin > 1.0D) {
                throw new IllegalArgumentException("Framing margin must be in (0, 1]");
            }
        }

        public static Framing of(
                final double halfFovVertical, final double aspect, final double margin) {
            return new Framing(halfFovVertical, halfHorizontalFov(halfFovVertical, aspect), margin);
        }

        private boolean contains(
                final ShowcaseCamera.Pose pose, final double x, final double y, final double z) {
            final double yaw = Math.toRadians(pose.yaw());
            final double pitch = Math.toRadians(pose.pitch());
            final double dx = x - pose.x();
            final double dy = y - pose.y();
            final double dz = z - pose.z();
            final double depth =
                    -dx * Math.sin(yaw) * Math.cos(pitch)
                            - dy * Math.sin(pitch)
                            + dz * Math.cos(yaw) * Math.cos(pitch);
            if (depth <= FIT_TOLERANCE) {
                return false;
            }
            final double horizontal = dx * Math.cos(yaw) + dz * Math.sin(yaw);
            final double vertical =
                    -dx * Math.sin(yaw) * Math.sin(pitch)
                            + dy * Math.cos(pitch)
                            + dz * Math.cos(yaw) * Math.sin(pitch);
            return Math.abs(horizontal / depth)
                            <= Math.tan(this.halfFovHorizontal) * this.margin + FIT_TOLERANCE
                    && Math.abs(vertical / depth)
                            <= Math.tan(this.halfFovVertical) * this.margin + FIT_TOLERANCE;
        }
    }

    public static boolean fits(
            final Plan plan,
            final double halfX,
            final double halfY,
            final double halfZ,
            final Framing framing) {
        for (int frame = 0; frame < SHOT_FRAMES; frame++) {
            final ShowcaseCamera.Pose pose = plan.at(frame);
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    for (int sz = -1; sz <= 1; sz += 2) {
                        if (!framing.contains(
                                pose,
                                plan.centreX() + sx * halfX,
                                plan.centreY() + sy * halfY,
                                plan.centreZ() + sz * halfZ)) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    public static double fitRadius(
            final double centreX,
            final double centreY,
            final double centreZ,
            final double halfX,
            final double halfY,
            final double halfZ,
            final double minimumHeight,
            final double ceilingY,
            final double startAngle,
            final Framing framing) {
        return fitRadius(
                centreX,
                centreY,
                centreZ,
                halfX,
                halfY,
                halfZ,
                minimumHeight,
                ceilingY,
                startAngle,
                framing,
                ELEVATION_DEGREES);
    }

    public static double fitRadius(
            final double centreX,
            final double centreY,
            final double centreZ,
            final double halfX,
            final double halfY,
            final double halfZ,
            final double minimumHeight,
            final double ceilingY,
            final double startAngle,
            final Framing framing,
            final double elevationDegrees) {
        if (!Double.isFinite(halfX)
                || !Double.isFinite(halfY)
                || !Double.isFinite(halfZ)
                || halfX <= 0.0D
                || halfY <= 0.0D
                || halfZ <= 0.0D) {
            throw new IllegalArgumentException("Box half extents must be finite and positive");
        }
        final double diagonal =
                Math.max(1.0D, Math.sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ) + 1.0D);
        return improveRadius(
                diagonal,
                radius -> {
                    final Plan plan =
                            Plan.of(
                                    centreX,
                                    centreY,
                                    centreZ,
                                    radius,
                                    minimumHeight,
                                    ceilingY,
                                    startAngle,
                                    elevationDegrees);
                    return fits(plan, halfX, halfY, halfZ, framing);
                });
    }

    public static boolean fits(final Plan plan, final double[] points, final Framing framing) {
        if (points.length % 3 != 0) {
            throw new IllegalArgumentException("Point array length must be a multiple of three");
        }
        for (int frame = 0; frame < SHOT_FRAMES; frame++) {
            final ShowcaseCamera.Pose pose = plan.at(frame);
            for (int index = 0; index < points.length; index += 3) {
                if (!framing.contains(pose, points[index], points[index + 1], points[index + 2])) {
                    return false;
                }
            }
        }
        return true;
    }

    public static double fitRadius(
            final double centreX,
            final double centreY,
            final double centreZ,
            final double[] points,
            final double minimumHeight,
            final double ceilingY,
            final double startAngle,
            final Framing framing) {
        return fitRadius(
                centreX,
                centreY,
                centreZ,
                points,
                minimumHeight,
                ceilingY,
                startAngle,
                framing,
                ELEVATION_DEGREES);
    }

    public static double fitRadius(
            final double centreX,
            final double centreY,
            final double centreZ,
            final double[] points,
            final double minimumHeight,
            final double ceilingY,
            final double startAngle,
            final Framing framing,
            final double elevationDegrees) {
        if (points.length < 3 || points.length % 3 != 0) {
            throw new IllegalArgumentException("At least one point is required");
        }
        double maxDistance = 1.0D;
        for (int index = 0; index < points.length; index += 3) {
            final double dx = points[index] - centreX;
            final double dy = points[index + 1] - centreY;
            final double dz = points[index + 2] - centreZ;
            maxDistance = Math.max(maxDistance, Math.sqrt(dx * dx + dy * dy + dz * dz) + 1.0D);
        }
        return improveRadius(
                maxDistance,
                radius -> {
                    final Plan plan =
                            Plan.of(
                                    centreX,
                                    centreY,
                                    centreZ,
                                    radius,
                                    minimumHeight,
                                    ceilingY,
                                    startAngle,
                                    elevationDegrees);
                    return fits(plan, points, framing);
                });
    }

    private static double improveRadius(
            final double initialHigh, final DoublePredicate fitsAtRadius) {
        double low = 0.0D;
        double high = initialHigh;
        while (!fitsAtRadius.test(high)) {
            high *= 2.0D;
            if (!Double.isFinite(high) || high > 1.0E7D) {
                throw new IllegalArgumentException("Scene cannot be framed within camera limits");
            }
        }
        for (int iteration = 0; iteration < 45; iteration++) {
            final double middle = (low + high) / 2.0D;
            if (fitsAtRadius.test(middle)) {
                high = middle;
            } else {
                low = middle;
            }
        }
        return high;
    }

    public record Plan(
            double centreX,
            double centreY,
            double centreZ,
            double radius,
            double startY,
            double endY,
            double startAngle,
            double elevationDegrees) {
        public Plan(
                final double centreX,
                final double centreY,
                final double centreZ,
                final double radius,
                final double startY,
                final double endY,
                final double startAngle) {
            this(centreX, centreY, centreZ, radius, startY, endY, startAngle, ELEVATION_DEGREES);
        }

        public static Plan of(
                final double centreX,
                final double centreY,
                final double centreZ,
                final double radius,
                final double endY,
                final double ceilingY,
                final double startAngle) {
            return of(
                    centreX,
                    centreY,
                    centreZ,
                    radius,
                    endY,
                    ceilingY,
                    startAngle,
                    ELEVATION_DEGREES);
        }

        public static Plan of(
                final double centreX,
                final double centreY,
                final double centreZ,
                final double radius,
                final double endY,
                final double ceilingY,
                final double startAngle,
                final double elevationDegrees) {
            if (!Double.isFinite(endY) || !Double.isFinite(ceilingY)) {
                throw new IllegalArgumentException("Camera height limits must be finite");
            }
            if (!Double.isFinite(elevationDegrees)
                    || elevationDegrees <= 0.0D
                    || elevationDegrees >= 90.0D) {
                throw new IllegalArgumentException(
                        "Camera elevation must be between 0 and 90 degrees");
            }
            if (endY > ceilingY) {
                throw new IllegalArgumentException("Minimum safe camera height exceeds ceiling");
            }
            final double height =
                    Math.min(
                            ceilingY,
                            Math.max(
                                    endY,
                                    centreY + radius * Math.tan(Math.toRadians(elevationDegrees))));
            return new Plan(
                    centreX,
                    centreY,
                    centreZ,
                    radius,
                    height,
                    height,
                    startAngle,
                    elevationDegrees);
        }

        public ShowcaseCamera.Pose at(final double frame) {
            final double u = frame / SHOT_FRAMES;
            final double angle = this.startAngle + 2.0D * Math.PI * REVOLUTIONS * u;
            final double x = this.centreX + Math.cos(angle) * this.radius;
            final double z = this.centreZ + Math.sin(angle) * this.radius;
            final double y = this.startY + (this.endY - this.startY) * u;
            final float yaw =
                    (float)
                            (Math.toDegrees(Math.atan2(this.centreZ - z, this.centreX - x))
                                    - 90.0D);
            final float pitch = (float) Math.toDegrees(Math.atan2(y - this.centreY, this.radius));
            return new ShowcaseCamera.Pose(x, y, z, yaw, pitch);
        }
    }
}
