package ml.mypals.vectorthree.fb.clips;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;

public final class ProjectLength {
    public static final int EMPTY_PROJECT_MARGIN = 100;

    public interface Holder {
        int vector3$projectLength();

        void vector3$setProjectLength(int ticks);
    }

    private ProjectLength() {}

    public static int explicit(EditorScene scene) {
        return ((Holder) scene).vector3$projectLength();
    }

    public static void setExplicit(EditorScene scene, int ticks) {
        ((Holder) scene).vector3$setProjectLength(Math.max(0, ticks));
    }

    public static int of(EditorScene scene, boolean emptyProject) {
        int length = explicit(scene);
        if (emptyProject) length = Math.max(length, lastKeyframe(scene) + EMPTY_PROJECT_MARGIN);
        return length;
    }

    private static int lastKeyframe(EditorScene scene) {
        int last = 0;
        for (KeyframeTrack track : scene.keyframeTracks) {
            if (!track.keyframesByTick.isEmpty()) last = Math.max(last, track.keyframesByTick.lastKey());
        }
        return last;
    }
}
