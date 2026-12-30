package ml.mypals.vectorthree.fb.clips;

import ml.mypals.vectorthree.core.clips.TimeMap;

import java.util.Map;
import java.util.TreeMap;

public final class ProjectMarkers {
    private static TimeMap cachedMap;
    private static TreeMap<Integer, ?> cachedSource;
    private static int cachedSize;
    private static TreeMap<Integer, ?> cached;

    private ProjectMarkers() {}

    // Markers are saved at archive ticks; a tick the project shows twice gets two markers, one it cuts out gets none.
    @SuppressWarnings("unchecked")
    public static synchronized <V> TreeMap<Integer, V> onTimeline(TreeMap<Integer, V> markers) {
        TimeMap map = ProjectClock.map();
        if (markers == null || map.isEmpty()) return markers;
        if (map == cachedMap && markers == cachedSource && markers.size() == cachedSize) return (TreeMap<Integer, V>) cached;
        TreeMap<Integer, V> result = new TreeMap<>();
        for (Map.Entry<Integer, V> entry : markers.entrySet()) {
            for (int tick : map.projectAll(entry.getKey())) result.putIfAbsent(tick, entry.getValue());
        }
        cachedMap = map;
        cachedSource = markers;
        cachedSize = markers.size();
        cached = result;
        return result;
    }
}
