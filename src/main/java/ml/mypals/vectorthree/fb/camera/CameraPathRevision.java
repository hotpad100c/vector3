package ml.mypals.vectorthree.fb.camera;

import com.google.gson.JsonArray;
import com.moulberry.flashback.FlashbackGson;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.fb.custom.CustomKeyframeType;
import ml.mypals.vectorthree.fb.expression.ExpressionBindings;

import java.lang.ref.WeakReference;

/** Counts only the edits that can move Flashback's camera path, which it otherwise rebuilds after every edit. */
public final class CameraPathRevision {
    private static WeakReference<EditorState> state = new WeakReference<>(null);
    private static int modCount;
    private static int revision;
    private static String tracks = "";

    private CameraPathRevision() {}

    public static int of(EditorState current, int currentModCount) {
        if (state.get() == current && modCount == currentModCount) return revision;
        String now = describe(current, currentModCount);
        if (state.get() != current || !now.equals(tracks)) revision++;
        state = new WeakReference<>(current);
        modCount = currentModCount;
        tracks = now;
        return revision;
    }

    private static String describe(EditorState current, int currentModCount) {
        JsonArray json = new JsonArray();
        long stamp = current.acquireRead();
        try {
            for (KeyframeTrack track : current.getCurrentScene(stamp).keyframeTracks) {
                // The path never samples custom types; an expression can read any track, though.
                if (track.keyframeType instanceof CustomKeyframeType<?>) continue;
                if (ExpressionBindings.any(track)) return "edit " + currentModCount;
                json.add(FlashbackGson.COMPRESSED.toJsonTree(track));
            }
        } finally {
            current.release(stamp);
        }
        return json.toString();
    }
}
