package ml.mypals.vectorthree.core.shape.media;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

public final class FrameCache {
    private static final double TOLERANCE = 1.0e-4;

    private final TreeMap<Double, VideoFrame> frames = new TreeMap<>();
    private VideoFrame shown;
    private VideoFrame previous;
    private int[] spare;

    public int[] acquire(int size) {
        int[] pixels = spare != null && spare.length == size ? spare : new int[size];
        spare = null;
        return pixels;
    }

    public void put(VideoFrame frame) {
        VideoFrame replaced = frames.put(frame.seconds(), frame);
        if (replaced != null) recycle(replaced);
    }

    public @Nullable VideoFrame find(double seconds, double interval) {
        Map.Entry<Double, VideoFrame> entry = frames.ceilingEntry(seconds - TOLERANCE);
        return entry == null || entry.getKey() - seconds >= interval - TOLERANCE ? null : entry.getValue();
    }

    public @Nullable VideoFrame last() {
        return frames.isEmpty() ? null : frames.lastEntry().getValue();
    }

    public void show(VideoFrame frame) {
        VideoFrame released = previous;
        previous = shown;
        shown = frame;
        if (released != null) recycle(released);
    }

    public void trim(double seconds, int maxFrames) {
        while (frames.size() > maxFrames) {
            recycle(seconds - frames.firstKey() > frames.lastKey() - seconds
                    ? frames.pollFirstEntry().getValue() : frames.pollLastEntry().getValue());
        }
    }

    public void keepOnly(VideoFrame kept) {
        drop(frame -> frame != kept);
    }

    public void dropCoarserThan(int level) {
        drop(frame -> frame.level() > level);
    }

    private void drop(Predicate<VideoFrame> dropped) {
        List<VideoFrame> before = new ArrayList<>(frames.values());
        frames.values().removeIf(dropped);
        before.forEach(this::recycle);
    }

    // The render thread may still be copying the shown or just-replaced frame.
    private void recycle(VideoFrame frame) {
        if (frame != shown && frame != previous && !frames.containsValue(frame)) spare = frame.pixels();
    }
}
