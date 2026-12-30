package io.github.brainage04.dimensionstructurevariants;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The optical centre is the midpoint of the projected silhouette, not the start chunk. */
public record GalleryFrame(Vec3 eye, float yaw, float pitch, Vec3 centre) {
    static final int FOV = 70;
    private static final double HALF_HEIGHT = Math.tan(Math.toRadians(FOV / 2.0));
    private static final double HALF_WIDTH = HALF_HEIGHT * 16.0 / 9.0;
    private static final double MARGIN = 0.84;

    static GalleryFrame fit(
            final BoundingBox bounds, final List<StructurePiece> pieces, final float pitch) {
        final Vec3 centre = AABB.of(bounds).getCenter();
        double best = Double.POSITIVE_INFINITY;
        GalleryFrame result = null;
        for (int angle = 45; angle < 360; angle += 90) {
            final Vec3 forward = Vec3.directionFromRotation(pitch, angle);
            final Vec3 right = Vec3.directionFromRotation(0, angle + 90);
            final Vec3 up = right.cross(forward);
            double left = Double.POSITIVE_INFINITY;
            double bottom = Double.POSITIVE_INFINITY;
            double top = Double.NEGATIVE_INFINITY;
            double farRight = Double.NEGATIVE_INFINITY;
            // At depth d a point must fit inside +/- d*tan(fov/2). Solving for the
            // camera's two lateral offsets gives four half-space bounds on distance.
            for (final StructurePiece piece : pieces) {
                final BoundingBox box = piece.getBoundingBox();
                for (int i = 0; i < 8; i++) {
                    final Vec3 point =
                            new Vec3(
                                            (i & 1) == 0 ? box.minX() : box.maxX() + 1,
                                            (i & 2) == 0 ? box.minY() : box.maxY() + 1,
                                            (i & 4) == 0 ? box.minZ() : box.maxZ() + 1)
                                    .subtract(centre);
                    final double depth = point.dot(forward);
                    final double x = point.dot(right);
                    final double y = point.dot(up);
                    left = Math.min(left, x + depth * HALF_WIDTH * MARGIN);
                    farRight = Math.max(farRight, x - depth * HALF_WIDTH * MARGIN);
                    bottom = Math.min(bottom, y + depth * HALF_HEIGHT * MARGIN);
                    top = Math.max(top, y - depth * HALF_HEIGHT * MARGIN);
                }
            }
            final double distance =
                    Math.max((farRight - left) / HALF_WIDTH, (top - bottom) / HALF_HEIGHT)
                            / (2 * MARGIN);
            if (distance < best) {
                best = distance;
                final Vec3 eye =
                        centre.subtract(forward.scale(distance))
                                .add(right.scale((farRight + left) / 2))
                                .add(up.scale((top + bottom) / 2));
                result = new GalleryFrame(eye, angle, pitch, centre);
            }
        }
        return result;
    }
}
