package ml.mypals.vectorthree.core.light;

/**
 * How the GPU copy of the world's occluding blocks is laid out. The copy is a window of {@code GX x GY x GZ}
 * 16-block sections around the camera; a section lives in the slot its coordinates wrap to, and a tag per slot
 * says which section the slot currently holds. Blocks that are see-through or do not fill their cell are marked in a
 * second plane; what they look like is a 16-bit shape per cell, kept in a page that only sections with such blocks
 * take. The GLSL in {@code include/light_voxel.glsl} mirrors this.
 */
public final class VoxelLayout {
    public static final int GX = 24, GY = 12, GZ = 24;
    public static final int SLOTS = GX * GY * GZ;
    public static final int PLANE = 128;
    public static final int WORDS = PLANE * 2;
    public static final int PRESENT = 1, FILLED = 2, SHAPED = 4;
    public static final int PAGES = 2048, PAGE_WORDS = 2048;
    public static final int MAX_SHAPES = 2048, SHAPE_WORDS = PLANE + 1;
    public static final int SHAPE_OPAQUE = 1 << 24, SHAPE_FULL = 1 << 25;
    public static final int MAX_BOXES = 64, BOX_TEXELS = 4;
    public static final int MAX_PARTS = 2048, PART_TEXELS = 3;

    private VoxelLayout() {}

    public static int hash(int sx, int sy, int sz) {
        return sx * 73856093 ^ sy * 19349663 ^ sz * 83492791;
    }

    public static int tag(int sx, int sy, int sz, int flags) {
        return hash(sx, sy, sz) & ~7 | flags;
    }

    public static int slot(int sx, int sy, int sz) {
        return (Math.floorMod(sy, GY) * GZ + Math.floorMod(sz, GZ)) * GX + Math.floorMod(sx, GX);
    }

    public static long key(int sx, int sy, int sz) {
        return (sx & 0x3FFFFFFL) | (sz & 0x3FFFFFFL) << 26 | (sy & 0xFFFL) << 52;
    }

    public static int bit(int x, int y, int z) {
        return (y * 16 + z) * 16 + x;
    }

    public static void set(int[] words, int offset, int x, int y, int z) {
        int bit = bit(x, y, z);
        words[offset + (bit >> 5)] |= 1 << (bit & 31);
    }

    public static void setShaped(int[] words, int offset, int x, int y, int z) {
        set(words, offset + PLANE, x, y, z);
    }

    public static boolean getShaped(int[] words, int offset, int x, int y, int z) {
        return get(words, offset + PLANE, x, y, z);
    }

    public static boolean get(int[] words, int offset, int x, int y, int z) {
        int bit = bit(x, y, z);
        return (words[offset + (bit >> 5)] >>> (bit & 31) & 1) != 0;
    }

    public static void setShape(int[] page, int x, int y, int z, int shape) {
        int cell = bit(x, y, z);
        page[cell >> 1] |= shape << ((cell & 1) * 16);
    }

    public static int getShape(int[] page, int x, int y, int z) {
        int cell = bit(x, y, z);
        return page[cell >> 1] >>> ((cell & 1) * 16) & 0xFFFF;
    }
}
