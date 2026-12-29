package ml.mypals.vectorthree.fb.timeline;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.core.timeline.TrackGroup;
import ml.mypals.vectorthree.core.timeline.TrackRows;
import ml.mypals.vectorthree.fb.clips.ClipKeyframeType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Groups of whole tracks that fold away in the timeline. Prefab groups are something else: they group keyframes. */
public final class TrackGroups {
    public interface SceneHolder {
        TrackGroup @Nullable [] vector3$trackGroups();
        void vector3$setTrackGroups(TrackGroup[] groups);
    }

    public interface TrackHolder {
        @Nullable String vector3$trackGroup();
        void vector3$setTrackGroup(@Nullable String id);
    }

    private TrackGroups() {}

    public static List<TrackGroup> all(EditorScene scene) {
        TrackGroup[] groups = ((SceneHolder) scene).vector3$trackGroups();
        return groups == null ? List.of() : Arrays.asList(groups);
    }

    public static @Nullable TrackGroup find(EditorScene scene, @Nullable String id) {
        if (id == null) return null;
        for (TrackGroup group : all(scene)) if (group.id().equals(id)) return group;
        return null;
    }

    public static @Nullable String tag(KeyframeTrack track) {
        return ((TrackHolder) track).vector3$trackGroup();
    }

    public static void setTag(KeyframeTrack track, @Nullable String id) {
        ((TrackHolder) track).vector3$setTrackGroup(id);
    }

    public static boolean groupable(KeyframeTrack track) {
        return track.keyframeType != ClipKeyframeType.INSTANCE;
    }

    public static @Nullable String groupOf(EditorScene scene, KeyframeTrack track) {
        String id = tag(track);
        return groupable(track) && find(scene, id) != null ? id : null;
    }

    public static TrackRows rows(EditorScene scene) {
        List<String> groups = new ArrayList<>(scene.keyframeTracks.size());
        Set<String> known = new HashSet<>(), collapsed = new HashSet<>();
        for (TrackGroup group : all(scene)) {
            known.add(group.id());
            if (group.collapsed()) collapsed.add(group.id());
        }
        for (KeyframeTrack track : scene.keyframeTracks) {
            groups.add(groupable(track) && known.contains(tag(track)) ? tag(track) : null);
        }
        return new TrackRows(groups, collapsed);
    }

    public static void create(EditorScene scene, String name, Collection<KeyframeTrack> tracks) {
        TrackGroup group = new TrackGroup(UUID.randomUUID().toString(), name, false);
        List<TrackGroup> groups = new ArrayList<>(all(scene));
        groups.add(group);
        store(scene, groups);
        assign(tracks, group.id());
    }

    public static void assign(Collection<KeyframeTrack> tracks, @Nullable String id) {
        for (KeyframeTrack track : tracks) if (groupable(track)) setTag(track, id);
    }

    public static void update(EditorScene scene, String id, UnaryOperator<TrackGroup> change) {
        List<TrackGroup> groups = new ArrayList<>(all(scene));
        groups.replaceAll(group -> group.id().equals(id) ? change.apply(group) : group);
        store(scene, groups);
    }

    public static void dissolve(EditorScene scene, String id) {
        for (KeyframeTrack track : scene.keyframeTracks) if (id.equals(tag(track))) setTag(track, null);
        List<TrackGroup> groups = new ArrayList<>(all(scene));
        groups.removeIf(group -> group.id().equals(id));
        store(scene, groups);
    }

    private static void store(EditorScene scene, List<TrackGroup> groups) {
        ((SceneHolder) scene).vector3$setTrackGroups(groups.toArray(TrackGroup[]::new));
    }
}
