package io.github.brainage04.dimensionstructurevariants;

public final class CameraPlan {
    /** The rate the film plays at, and the frame counter's unit. */
    public static final int FRAMES_PER_SECOND = 30;

    /** What a shot lasts from its first frame to its last. */
    public static final int SHOT_SECONDS = 4;

    /** The last frame's number: frame 0 is the start pose and this one the end pose. */
    public static final int SHOT_FRAMES = SHOT_SECONDS * FRAMES_PER_SECOND;

    /** The first frame with the palette on: the shot's 2-second mark. */
    public static final int PALETTE_FRAME = SHOT_FRAMES / 2;

    public static final double REVOLUTIONS = 0.5D;

    public static final double ELEVATION_DEGREES = 20.0D;

    private CameraPlan() {}

    public static double framingRadius(double sphereRadius, double halfFovRadians) {
        if (!Double.isFinite(sphereRadius) || sphereRadius <= 0.0D) {
            throw new IllegalArgumentException("Enclosing sphere radius must be finite and positive");
        }
        if (!Double.isFinite(halfFovRadians)
                || halfFovRadians <= 0.0D
                || halfFovRadians >= Math.PI / 2.0D) {
            throw new IllegalArgumentException("Half FOV must be between zero and pi/2 radians");
        }
        return sphereRadius / Math.sin(halfFovRadians);
    }

    public record Plan(
            double centreX,
            double centreY,
            double centreZ,
            double radius,
            double startY,
            double endY,
            double startAngle) {
        /** {@code endY} supplies the minimum safe height, not a descent destination. */
        public static Plan of(
                double centreX,
                double centreY,
                double centreZ,
                double radius,
                double endY,
                double ceilingY,
                double startAngle) {
            if (!Double.isFinite(endY) || !Double.isFinite(ceilingY)) {
                throw new IllegalArgumentException("Camera height limits must be finite");
            }
            if (endY > ceilingY) {
                throw new IllegalArgumentException("Minimum safe camera height exceeds ceiling");
            }
            double height =
                    Math.min(
                            ceilingY,
                            Math.max(
                                    endY,
                                    centreY
                                            + radius
                                                    * Math.tan(
                                                            Math.toRadians(ELEVATION_DEGREES))));
            return new Plan(centreX, centreY, centreZ, radius, height, height, startAngle);
        }

        /** The camera at {@code frame}, a film frame number or a point between two of them. */
        public ShowcaseCamera.Pose at(double frame) {
            double u = frame / SHOT_FRAMES;
            double angle = startAngle + 2.0D * Math.PI * REVOLUTIONS * u;
            double x = centreX + Math.cos(angle) * radius;
            double z = centreZ + Math.sin(angle) * radius;
            double y = startY + (endY - startY) * u;
            float yaw = (float) (Math.toDegrees(Math.atan2(centreZ - z, centreX - x)) - 90.0D);
            float pitch = (float) Math.toDegrees(Math.atan2(y - centreY, radius));
            return new ShowcaseCamera.Pose(x, y, z, yaw, pitch);
        }
    }
}
