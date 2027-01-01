package io.github.brainage04.dimensionstructurevariants;

public final class CameraPlan {
    public static final int FRAMES_PER_SECOND = 30;

    public static final int SHOT_SECONDS = 4;

    public static final int SHOT_FRAMES = SHOT_SECONDS * FRAMES_PER_SECOND;

    public static final int PALETTE_FRAME = SHOT_FRAMES / 2;

    public static final double REVOLUTIONS = 0.5D;

    public static final double ELEVATION_DEGREES = 20.0D;

    private CameraPlan() {}

    public static double framingRadius(final double sphereRadius, final double halfFovRadians) {
        if (!Double.isFinite(sphereRadius) || sphereRadius <= 0.0D) {
            throw new IllegalArgumentException(
                    "Enclosing sphere radius must be finite and positive");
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
