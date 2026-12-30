package ml.mypals.vectorthree.core.light;

import java.util.Arrays;

/** The space one block fills, as 16 x 16 x 16 cells; the bits are ordered like those of a section in {@link VoxelLayout}. */
public final class ShapeGrid {
    public static final int RES = 16;
    private static final float INSET = 1e-3f;

    public interface Holes {
        boolean at(float s, float t);
    }

    private final int[] words = new int[VoxelLayout.PLANE];

    public int[] words() { return words; }

    public boolean get(int x, int y, int z) { return VoxelLayout.get(words, 0, x, y, z); }

    public boolean isEmpty() {
        for (int word : words) if (word != 0) return false;
        return true;
    }

    public boolean isFull() {
        for (int word : words) if (word != -1) return false;
        return true;
    }

    public void fill() { Arrays.fill(words, -1); }

    public void box(double x0, double y0, double z0, double x1, double y1, double z1) {
        for (int y = low(y0); y < high(y1); y++)
            for (int z = low(z0); z < high(z1); z++)
                for (int x = low(x0); x < high(x1); x++) VoxelLayout.set(words, 0, x, y, z);
    }

    private static int low(double value) { return Math.clamp((int) Math.floor(value * RES + 1e-4), 0, RES); }
    private static int high(double value) { return Math.clamp((int) Math.ceil(value * RES - 1e-4), 0, RES); }

    /** Marks the cells right behind a face. {@code corners} holds four xyz corners, counter-clockwise from outside. */
    public void face(float[] corners, Holes holes) {
        float ax = corners[3] - corners[0], ay = corners[4] - corners[1], az = corners[5] - corners[2];
        float bx = corners[9] - corners[0], by = corners[10] - corners[1], bz = corners[11] - corners[2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 1e-8f) return;
        nx *= INSET / length;
        ny *= INSET / length;
        nz *= INSET / length;
        int across = samples(ax, ay, az), down = samples(bx, by, bz);
        for (int i = 0; i < across; i++) {
            float s = (i + 0.5f) / across;
            for (int j = 0; j < down; j++) {
                float t = (j + 0.5f) / down;
                if (holes.at(s, t)) continue;
                mark(blend(corners, 0, s, t) - nx, blend(corners, 1, s, t) - ny, blend(corners, 2, s, t) - nz);
            }
        }
    }

    private static int samples(float x, float y, float z) {
        return Math.clamp((int) Math.ceil(Math.sqrt(x * x + y * y + z * z) * RES * 2), 1, 64);
    }

    private static float blend(float[] corners, int axis, float s, float t) {
        return (corners[axis] * (1 - s) + corners[3 + axis] * s) * (1 - t)
                + (corners[9 + axis] * (1 - s) + corners[6 + axis] * s) * t;
    }

    private void mark(float x, float y, float z) {
        int cx = (int) Math.floor(x * RES), cy = (int) Math.floor(y * RES), cz = (int) Math.floor(z * RES);
        if ((cx | cy | cz) < 0 || cx >= RES || cy >= RES || cz >= RES) return;
        VoxelLayout.set(words, 0, cx, cy, cz);
    }
}
