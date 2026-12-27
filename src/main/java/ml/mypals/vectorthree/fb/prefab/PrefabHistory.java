package ml.mypals.vectorthree.fb.prefab;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.fb.editor.HistoryWindow;
import ml.mypals.vectorthree.fb.timeline.TrackGroups;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * History actions only rebuild tracks and keyframes, so a track an undo or redo brings back loses its
 * name, colour and track group. Each push remembers those for the tracks it removes and adds; undo puts back
 * the removed ones, redo the added ones. Tracks the entry left alone keep their own fields untouched.
 */
public final class PrefabHistory {
    public record Meta(@Nullable String name, int colour, @Nullable String trackGroup) {
        static Meta of(KeyframeTrack track) {
            return new Meta(track.customName, track.customColour, TrackGroups.tag(track));
        }

        void applyTo(KeyframeTrack track) {
            track.customName = name;
            track.customColour = colour;
            TrackGroups.setTag(track, trackGroup);
        }
    }

    public record Change(Map<Integer, Meta> removed, Map<Integer, Meta> added) {}

    public interface Store {
        Map<EditorSceneHistoryEntry, Change> vector3$prefabChanges();
        boolean vector3$replaceLast(EditorSceneHistoryEntry entry, EditorSceneHistoryEntry replacement);
    }

    private static @Nullable List<KeyframeTrack> beforePush;

    private PrefabHistory() {}

    public static void beforePush(EditorScene scene) {
        beforePush = new ArrayList<>(scene.keyframeTracks);
    }

    public static void afterPush(EditorScene scene, EditorSceneHistoryEntry entry) {
        List<KeyframeTrack> before = beforePush;
        beforePush = null;
        if (before == null) return;
        Set<KeyframeTrack> now = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        now.addAll(scene.keyframeTracks);
        Set<KeyframeTrack> old = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        old.addAll(before);
        Map<Integer, Meta> removed = new LinkedHashMap<>();
        for (int i = 0; i < before.size(); i++) {
            if (!now.contains(before.get(i))) removed.put(i, Meta.of(before.get(i)));
        }
        Map<Integer, Meta> added = new LinkedHashMap<>();
        for (int i = 0; i < scene.keyframeTracks.size(); i++) {
            if (!old.contains(scene.keyframeTracks.get(i))) added.put(i, Meta.of(scene.keyframeTracks.get(i)));
        }
        if (!removed.isEmpty() || !added.isEmpty()) changes(scene).put(entry, new Change(removed, added));
    }

    /** Swaps the step just taken for one that adds the same tracks elsewhere; false when it is no longer the last. */
    public static boolean replaceLast(EditorScene scene, EditorSceneHistoryEntry entry, EditorSceneHistoryEntry replacement) {
        Store store = (Store) ((HistoryWindow.SceneHistory) scene).vector3$history();
        if (!store.vector3$replaceLast(entry, replacement)) return false;
        Map<Integer, Meta> added = new LinkedHashMap<>();
        for (EditorSceneHistoryAction action : replacement.redo()) {
            if (action instanceof EditorSceneHistoryAction.AddTrack add) {
                added.put(add.trackIndex(), Meta.of(scene.keyframeTracks.get(add.trackIndex())));
            }
        }
        store.vector3$prefabChanges().remove(entry);
        store.vector3$prefabChanges().put(replacement, new Change(new LinkedHashMap<>(), added));
        return true;
    }

    public static void refreshAdded(EditorScene scene, EditorSceneHistoryEntry entry) {
        Change change = changes(scene).get(entry);
        if (change == null) return;
        refresh(scene, change.added());
    }

    public static void refreshRemoved(EditorScene scene, EditorSceneHistoryEntry entry) {
        Change change = changes(scene).get(entry);
        if (change != null) refresh(scene, change.removed());
    }

    private static void refresh(EditorScene scene, Map<Integer, Meta> metas) {
        metas.replaceAll((index, meta) -> index < scene.keyframeTracks.size()
                ? Meta.of(scene.keyframeTracks.get(index)) : meta);
    }

    public static void undone(EditorScene scene, EditorSceneHistoryEntry entry) {
        Change change = changes(scene).get(entry);
        if (change != null) apply(scene, change.removed());
    }

    public static void redone(EditorScene scene, EditorSceneHistoryEntry entry) {
        Change change = changes(scene).get(entry);
        if (change != null) apply(scene, change.added());
    }

    private static Map<EditorSceneHistoryEntry, Change> changes(EditorScene scene) {
        return ((Store) ((HistoryWindow.SceneHistory) scene).vector3$history()).vector3$prefabChanges();
    }

    private static void apply(EditorScene scene, Map<Integer, Meta> metas) {
        metas.forEach((index, meta) -> {
            if (index < scene.keyframeTracks.size()) meta.applyTo(scene.keyframeTracks.get(index));
        });
    }
}
