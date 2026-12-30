package ml.mypals.vectorthree.fb.clips;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.change.KeyframeChangeFreeze;
import com.moulberry.flashback.keyframe.impl.FreezeKeyframe;
import com.moulberry.flashback.keyframe.types.FreezeKeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.core.clips.Holds;
import ml.mypals.vectorthree.fb.timeline.TrackManagement;
import ml.mypals.vectorthree.mixin.flashback.FreezeKeyframeAccessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class FreezePairs {
    private FreezePairs() {}

    public static Holds holds(EditorScene scene) {
        if (scene == null) return Holds.NONE;
        List<Holds.Hold> all = new ArrayList<>();
        for (KeyframeTrack track : scene.keyframeTracks) {
            if (track.keyframeType != FreezeKeyframeType.INSTANCE || !track.enabled || !TrackManagement.audible(track)) continue;
            List<Integer> ticks = new ArrayList<>();
            List<Integer> delays = new ArrayList<>();
            for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
                ticks.add(entry.getKey());
                delays.add(entry.getValue() instanceof FreezeKeyframe freeze ? ((FreezeKeyframeAccessor) freeze).vector3$frozenDelay() : 0);
            }
            all.addAll(Holds.pairs(ticks, delays).list());
        }
        return Holds.of(all);
    }

    public static KeyframeChangeFreeze change(float tick) {
        Holds.Hold hold = ProjectClock.holds().at((int) Math.floor(tick));
        return hold == null ? new KeyframeChangeFreeze(false, 0) : new KeyframeChangeFreeze(true, Math.clamp(hold.delay(), 0, 10));
    }
}
