package io.github.brainage04.dimensionstructurevariants;

/**
 * Counts the blocks of a structure a camera sees, to pick the diagonal a picture is taken from. A
 * block is seen when the straight line from the camera to its centre crosses no other block that
 * blocks the view before it (the walk is the voxel traversal of Amanatides and Woo, "A Fast Voxel
 * Traversal Algorithm for Ray Tracing", 1987).
 */
public final class PictureVisibility {
    private static final double CENTRE = 0.5D;

    private PictureVisibility() {}

    /** The blocks of the world as the picture sees them. */
    public interface Grid {
        /** Whether the block at the position hides what is behind it. */
        boolean blocksView(int x, int y, int z);
    }

    /**
     * @param targets {@code {x, y, z}} of each block to count
     * @return how many of the targets the camera at the point sees
     */
    public static int count(
            Grid grid, double cameraX, double cameraY, double cameraZ, int[][] targets) {
        int seen = 0;
        for (int[] target : targets) {
            if (sees(grid, cameraX, cameraY, cameraZ, target[0], target[1], target[2])) seen++;
        }
        return seen;
    }

    static boolean sees(
            Grid grid,
            double cameraX,
            double cameraY,
            double cameraZ,
            int targetX,
            int targetY,
            int targetZ) {
        double dx = targetX + CENTRE - cameraX;
        double dy = targetY + CENTRE - cameraY;
        double dz = targetZ + CENTRE - cameraZ;
        int x = (int) Math.floor(cameraX);
        int y = (int) Math.floor(cameraY);
        int z = (int) Math.floor(cameraZ);
        int stepX = dx > 0 ? 1 : -1;
        int stepY = dy > 0 ? 1 : -1;
        int stepZ = dz > 0 ? 1 : -1;
        double deltaX = dx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dx);
        double deltaY = dy == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dy);
        double deltaZ = dz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0D / dz);
        double nextX = dx == 0 ? Double.POSITIVE_INFINITY : boundary(cameraX, x, stepX) * deltaX;
        double nextY = dy == 0 ? Double.POSITIVE_INFINITY : boundary(cameraY, y, stepY) * deltaY;
        double nextZ = dz == 0 ? Double.POSITIVE_INFINITY : boundary(cameraZ, z, stepZ) * deltaZ;
        int steps = Math.abs(targetX - x) + Math.abs(targetY - y) + Math.abs(targetZ - z);
        for (int i = 0; i <= steps; i++) {
            if (x == targetX && y == targetY && z == targetZ) return true;
            if (grid.blocksView(x, y, z)) return false;
            if (nextX <= nextY && nextX <= nextZ) {
                x += stepX;
                nextX += deltaX;
            } else if (nextY <= nextZ) {
                y += stepY;
                nextY += deltaY;
            } else {
                z += stepZ;
                nextZ += deltaZ;
            }
        }
        return false;
    }

    /** The distance, in blocks, from the camera along an axis to the edge of its block. */
    private static double boundary(double position, int cell, int step) {
        return step > 0 ? cell + 1 - position : position - cell;
    }
}
