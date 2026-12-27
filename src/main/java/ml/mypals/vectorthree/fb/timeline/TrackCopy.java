package ml.mypals.vectorthree.fb.timeline;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.fb.prefab.PrefabHistory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Copied tracks that are still being dragged. Reordering is not in the history, so their undo step has to follow them. */
public final class TrackCopy {
    private final List<KeyframeTrack> copies;
    private final List<Integer> places = new ArrayList<>();
    private EditorSceneHistoryEntry entry;

    private TrackCopy(List<KeyframeTrack> copies, int at, EditorSceneHistoryEntry entry) {
        this.copies = copies;
        this.entry = entry;
        for (int i = 0; i < copies.size(); i++) places.add(at + i);
    }

    public static TrackCopy make(EditorScene scene, List<Integer> sources) {
        List<KeyframeTrack> originals = sources.stream().map(scene.keyframeTracks::get).toList();
        int at = sources.getFirst();
        EditorSceneHistoryEntry entry = TrackMove.copyTracks(scene, sources, at);
        scene.push(entry);
        List<KeyframeTrack> copies = List.copyOf(scene.keyframeTracks.subList(at, at + sources.size()));
        for (int i = 0; i < copies.size(); i++) {
            KeyframeTrack original = originals.get(i), copy = copies.get(i);
            copy.enabled = original.enabled;
            copy.customName = original.customName;
            copy.customColour = original.customColour;
            TrackGroups.setTag(copy, TrackGroups.tag(original));
        }
        return new TrackCopy(copies, at, entry);
    }

    public List<KeyframeTrack> copies() {
        return copies;
    }

    void moved(EditorScene scene) {
        Map<Integer, Integer> moves = new HashMap<>();
        for (int i = 0; i < copies.size(); i++) {
            int now = scene.keyframeTracks.indexOf(copies.get(i));
            if (now < 0) return;
            moves.put(places.get(i), now);
        }
        EditorSceneHistoryEntry relocated = TrackMove.relocateCopies(entry, moves);
        if (!PrefabHistory.replaceLast(scene, entry, relocated)) return;
        entry = relocated;
        places.replaceAll(moves::get);
    }
}
