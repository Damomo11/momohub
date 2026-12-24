package dev.momohub.vault;

/** Pure geometry helpers for projecting and clipping vault outlines. */
public final class VaultGeometry {
    /** Corner indices use bit 0 = max X, bit 1 = max Y, bit 2 = max Z. */
    public static final int[][] BOX_EDGES = {
        {0, 1}, {0, 2}, {0, 4},
        {1, 3}, {1, 5},
        {2, 3}, {2, 6},
        {3, 7},
        {4, 5}, {4, 6},
        {5, 7},
        {6, 7}
    };

    private VaultGeometry() {}

    public static double cornerX(int index, double x, double expand) {
        return (index & 1) == 0 ? x - expand : x + 1.0 + expand;
    }

    public static double cornerY(int index, double y, double expand) {
        return (index & 2) == 0 ? y - expand : y + 1.0 + expand;
    }

    public static double cornerZ(int index, double z, double expand) {
        return (index & 4) == 0 ? z - expand : z + 1.0 + expand;
    }

    public static boolean inRange(VaultKey key, int x, int y, int z, long rangeBlocks) {
        long dx = (long) key.x() - x;
        long dy = (long) key.y() - y;
        long dz = (long) key.z() - z;
        return dx * dx + dy * dy + dz * dz <= rangeBlocks * rangeBlocks;
    }

    public static boolean inHorizontalRange(VaultKey key,double x,double z,int radius) {
        double dx=key.x()+0.5-x;
        double dz=key.z()+0.5-z;
        return dx*dx+dz*dz<=(double)radius*radius;
    }

    /** Liang-Barsky clipping. Returns {x1, y1, x2, y2} or null when fully outside. */
    public static float[] clip(float x1, float y1, float x2, float y2,
                               float minX, float minY, float maxX, float maxY) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float t0 = 0.0F;
        float t1 = 1.0F;
        float[] p = {-dx, dx, -dy, dy};
        float[] q = {x1 - minX, maxX - x1, y1 - minY, maxY - y1};
        for (int i = 0; i < 4; i++) {
            if (Math.abs(p[i]) < 1.0e-6F) {
                if (q[i] < 0.0F) return null;
                continue;
            }
            float r = q[i] / p[i];
            if (p[i] < 0.0F) {
                if (r > t1) return null;
                if (r > t0) t0 = r;
            } else {
                if (r < t0) return null;
                if (r < t1) t1 = r;
            }
        }
        return new float[] {x1 + t0 * dx, y1 + t0 * dy, x1 + t1 * dx, y1 + t1 * dy};
    }
}
