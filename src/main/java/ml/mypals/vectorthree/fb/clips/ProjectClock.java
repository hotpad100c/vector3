package ml.mypals.vectorthree.fb.clips;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.record.FlashbackMeta;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.core.clips.ClipRef;
import ml.mypals.vectorthree.core.clips.Holds;
import ml.mypals.vectorthree.core.clips.TimeMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ProjectClock {
    private static volatile TimeMap map = TimeMap.EMPTY;
    private static volatile Holds holds = Holds.NONE;
    private static volatile boolean open;
    private static volatile int end;
    private static volatile int tick;
    private static volatile int lastTick;
    private static volatile Object server;

    private ProjectClock() {}

    public static void reset() {
        map = TimeMap.EMPTY;
        holds = Holds.NONE;
        open = false;
        end = 0;
        tick = 0;
        lastTick = 0;
        playing = false;
        server = null;
    }

    public static boolean active() {
        return !map.isEmpty();
    }

    public static TimeMap map() {
        return map;
    }

    public static Holds holds() {
        return holds;
    }

    // The timeline runs past the last frame only for clips or an explicit length, not for freeze holds alone.
    public static boolean open() {
        return open;
    }

    public static int end() {
        return end;
    }

    public static int tick() {
        return tick;
    }

    public static int lastTick() {
        return lastTick;
    }

    public static void set(int project) {
        tick = project;
    }

    private static volatile boolean playing;

    public static boolean playing() {
        return playing;
    }

    public static void beginTick(boolean isPlaying) {
        lastTick = tick;
        playing = isPlaying;
    }

    public static boolean isNewServer(Object current) {
        if (server == current) return false;
        server = current;
        return true;
    }

    public static void refresh(EditorScene scene) {
        KeyframeTrack track = scene == null ? null : ClipProject.clipTrack(scene);
        TimeMap next = TimeMap.EMPTY;
        if (track != null) {
            List<TimeMap.Segment> segments = new ArrayList<>();
            for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
                if (!(entry.getValue() instanceof ClipKeyframeType.ClipKeyframe clip)) continue;
                ClipRef ref = clip.value;
                if (ref.composed()) segments.add(new TimeMap.Segment(entry.getKey(), ref.length(), ref.visibleStart()));
            }
            next = TimeMap.of(segments);
        }
        Holds nextHolds = FreezePairs.holds(scene);
        ReplayServer server = Flashback.getReplayServer();
        int baseEnd;
        if (scene != null && server != null) {
            FlashbackMeta meta = server.getMetadata();
            int length = ProjectLength.of(scene, EmptyProject.isEmptyProject(meta));
            if (next.isEmpty() && length > meta.totalTicks) next = TimeMap.of(List.of(new TimeMap.Segment(0, meta.totalTicks, 0)));
            open = !next.isEmpty();
            if (next.isEmpty() && !nextHolds.isEmpty()) next = TimeMap.of(List.of(new TimeMap.Segment(0, meta.totalTicks, 0)));
            baseEnd = Math.max(next.end(), next.isEmpty() ? 0 : length);
        } else {
            open = !next.isEmpty();
            baseEnd = next.end();
        }
        holds = nextHolds;
        end = nextHolds.extend(baseEnd);
        next = nextHolds.apply(next);
        map = next;
    }
}
