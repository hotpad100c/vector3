package ml.mypals.vectorthree.core.shape.media;

public final class VideoResolution {
    public static final int COARSEST = 3;
    private static final long COARSEN_DELAY_NANOS = 500_000_000L;
    private static final double COARSEN_MARGIN = 1.15;

    private int level = COARSEST;
    private long lastNeeded;

    public static int scaled(int size, int level) {
        return Math.max(1, (size + (1 << level) - 1) >> level);
    }

    public static int levelFor(int videoHeight, double screenHeight) {
        int level = 0;
        while (level < COARSEST && scaled(videoHeight, level + 1) >= screenHeight) level++;
        return level;
    }

    // Several views may draw the same video each frame, so the sharpest one keeps the level from dropping.
    public int update(int videoHeight, double screenHeight, long nanos) {
        int wanted = levelFor(videoHeight, screenHeight);
        if (wanted <= level) {
            level = wanted;
            lastNeeded = nanos;
        } else if (nanos - lastNeeded > COARSEN_DELAY_NANOS) {
            level = Math.max(level, levelFor(videoHeight, screenHeight * COARSEN_MARGIN));
        }
        return level;
    }
}
