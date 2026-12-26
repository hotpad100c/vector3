package ml.mypals.vectorthree.core.shape.media;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class FrameCache {
    private static final double TOLERANCE = 1.0e-4;

    private final TreeMap<Double, int[]> frames = new TreeMap<>();
    private int[] shown;
    private int[] previous;
    private int[] spare;

    public int[] acquire(int size) {
        int[] pixels = spare != null && spare.length == size ? spare : new int[size];
        spare = null;
        return pixels;
    }

    public void put(double seconds, int[] pixels) {
        int[] replaced = frames.put(seconds, pixels);
        if (replaced != null) recycle(replaced);
    }

    public @Nullable int[] find(double seconds, double interval) {
        Map.Entry<Double, int[]> entry = frames.ceilingEntry(seconds - TOLERANCE);
        return entry == null || entry.getKey() - seconds >= interval - TOLERANCE ? null : entry.getValue();
    }

    public @Nullable int[] last() {
        return frames.isEmpty() ? null : frames.lastEntry().getValue();
    }

    public void show(int[] pixels) {
        int[] released = previous;
        previous = shown;
        shown = pixels;
        if (released != null) recycle(released);
    }

    public void trim(double seconds, int maxFrames) {
        while (frames.size() > maxFrames) {
            recycle(seconds - frames.firstKey() > frames.lastKey() - seconds
                    ? frames.pollFirstEntry().getValue() : frames.pollLastEntry().getValue());
        }
    }

    public void keepOnly(int[] pixels) {
        List<int[]> dropped = new ArrayList<>(frames.values());
        frames.values().removeIf(frame -> frame != pixels);
        dropped.forEach(this::recycle);
    }

    // The render thread may still be copying the shown or just-replaced frame.
    private void recycle(int[] pixels) {
        if (pixels != shown && pixels != previous && !frames.containsValue(pixels)) spare = pixels;
    }
}
