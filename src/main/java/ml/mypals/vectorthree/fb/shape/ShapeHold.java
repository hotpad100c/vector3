package ml.mypals.vectorthree.fb.shape;

import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.state.RealTimeMapping;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Outside its keyframes a shape shows the nearest one: the last it passed, or its first when none was passed yet. */
public final class ShapeHold {
    private ShapeHold() {}

    public static Map<String, List<KeyframeTrack>> tracksByShape(EditorScene scene) {
        Map<String, List<KeyframeTrack>> tracks = new HashMap<>();
        for (KeyframeTrack track : scene.keyframeTracks) {
            String shape = track.enabled ? shapeOf(track) : null;
            if (shape != null) tracks.computeIfAbsent(shape, id -> new ArrayList<>(1)).add(track);
        }
        return tracks;
    }

    public static @Nullable KeyframeChange change(KeyframeTrack track, Map<String, List<KeyframeTrack>> tracks,
            float tick, @Nullable RealTimeMapping mapping) {
        String shape = shapeOf(track);
        if (shape == null || holder(tracks.getOrDefault(shape, List.of(track)), tick) != track) return null;
        int key = tick < track.keyframesByTick.firstKey() ? track.keyframesByTick.firstKey() : track.keyframesByTick.lastKey();
        // Evaluated at the keyframe's tick, not read off it: with per-channel keys it holds only some of the values.
        return track.createKeyframeChange(key, mapping);
    }

    private static @Nullable KeyframeTrack holder(List<KeyframeTrack> tracks, float tick) {
        KeyframeTrack passed = null, coming = null;
        for (KeyframeTrack track : tracks) {
            int first = track.keyframesByTick.firstKey(), last = track.keyframesByTick.lastKey();
            if (tick >= first && tick <= last) return null;
            if (tick > last) {
                if (passed == null || last > passed.keyframesByTick.lastKey()) passed = track;
            } else if (coming == null || first < coming.keyframesByTick.firstKey()) {
                coming = track;
            }
        }
        return passed != null ? passed : coming;
    }

    private static @Nullable String shapeOf(KeyframeTrack track) {
        return track.keyframeType == ShapeKeyframeType.INSTANCE && !track.keyframesByTick.isEmpty()
                && track.keyframesByTick.firstEntry().getValue() instanceof ShapeKeyframe shape ? shape.value.shapeId() : null;
    }
}
