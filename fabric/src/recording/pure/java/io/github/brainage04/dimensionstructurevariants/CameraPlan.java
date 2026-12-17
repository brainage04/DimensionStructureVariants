package io.github.brainage04.dimensionstructurevariants;

import java.util.function.DoublePredicate;

public final class CameraPlan {
    public static final int FRAMES_PER_SECOND = 60;

    public static final int SHOT_SECONDS = 2;

    public static final int SHOT_FRAMES = SHOT_SECONDS * FRAMES_PER_SECOND;

    public static final int PALETTE_FRAME = SHOT_FRAMES / 2;

    public static final int STATE_FRAMES = SHOT_FRAMES / 2;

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

    public record Plan(
            double centreX,
            double centreY,
            double centreZ,
            double radius,
            double startY,
            double endY,
            double startAngle) {
        public static Plan of(
                final double centreX,
                final double centreY,
                final double centreZ,
                final double radius,
                final double endY,
                final double ceilingY,
                final double startAngle) {
            if (!Double.isFinite(endY) || !Double.isFinite(ceilingY)) {
                throw new IllegalArgumentException("Camera height limits must be finite");
            }
            if (endY > ceilingY) {
                throw new IllegalArgumentException("Minimum safe camera height exceeds ceiling");
            }
            final double height =
                    Math.min(
                            ceilingY,
                            Math.max(
                                    endY,
                                    centreY
                                            + radius
                                                    * Math.tan(Math.toRadians(ELEVATION_DEGREES))));
            return new Plan(centreX, centreY, centreZ, radius, height, height, startAngle);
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
