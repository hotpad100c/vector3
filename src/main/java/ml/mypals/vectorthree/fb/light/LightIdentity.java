package ml.mypals.vectorthree.fb.light;

import com.google.gson.Gson;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.core.light.Light;
import ml.mypals.vectorthree.fb.custom.CustomKeyframe;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** Every light track is one light: its keyframes share an ID that no other track of the scene has. */
public final class LightIdentity {
    private static final String PREFIX = "vector3:timeline/";

    public static final TypeAdapterFactory LOADER = new TypeAdapterFactory() {
        @Override
        public <T> @Nullable TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            if (type.getRawType() != EditorScene.class) return null;
            TypeAdapter<T> delegate = gson.getDelegateAdapter(this, type);
            return new TypeAdapter<>() {
                @Override public void write(JsonWriter out, T value) throws IOException { delegate.write(out, value); }

                @Override
                public T read(JsonReader in) throws IOException {
                    T value = delegate.read(in);
                    if (value instanceof EditorScene scene) fill(scene);
                    return value;
                }
            };
        }
    };

    private LightIdentity() {}

    public static String newId() {
        return PREFIX + UUID.randomUUID();
    }

    @SuppressWarnings("unchecked")
    public static @Nullable CustomKeyframe<Light> keyframe(@Nullable Keyframe keyframe) {
        return keyframe instanceof CustomKeyframe<?> custom && custom.value instanceof Light ? (CustomKeyframe<Light>) custom : null;
    }

    public static @Nullable Light light(@Nullable Keyframe keyframe) {
        return keyframe instanceof CustomKeyframe<?> custom && custom.value instanceof Light light ? light : null;
    }

    public static void fill(EditorScene scene) {
        fill(scene, Map.of());
    }

    /** The light of each track, to hand back to {@link #fill} when old history without IDs has been undone or redone. */
    public static Map<KeyframeTrack, String> ids(EditorScene scene) {
        Map<KeyframeTrack, String> ids = new IdentityHashMap<>();
        for (KeyframeTrack track : scene.keyframeTracks) {
            Light light = track.keyframesByTick.isEmpty() ? null : light(track.keyframesByTick.firstEntry().getValue());
            if (light != null) ids.put(track, light.id());
        }
        return ids;
    }

    public static void fill(EditorScene scene, Map<KeyframeTrack, String> known) {
        if (scene.keyframeTracks == null) return;
        Set<String> used = new HashSet<>();
        for (int index = 0; index < scene.keyframeTracks.size(); index++) {
            KeyframeTrack track = scene.keyframeTracks.get(index);
            if (track.keyframeType != LightKeyframeType.INSTANCE || track.keyframesByTick.isEmpty()) continue;
            String id = null;
            for (Keyframe keyframe : track.keyframesByTick.values()) {
                Light light = light(keyframe);
                if (light != null && !light.id().isEmpty() && !used.contains(light.id())) {
                    id = light.id();
                    break;
                }
            }
            if (id == null && !used.contains(known.get(track))) id = known.get(track);
            if (id == null) id = derivedId(index, track);
            used.add(id);
            for (Keyframe keyframe : track.keyframesByTick.values()) {
                CustomKeyframe<Light> light = keyframe(keyframe);
                if (light != null && !id.equals(light.value.id())) light.value = light.value.withIdentity(id, light.value.name());
            }
        }
    }

    // Derived from the saved track, so an old project that is opened but never saved gets the same IDs every time.
    private static String derivedId(int index, KeyframeTrack track) {
        Map.Entry<Integer, Keyframe> first = track.keyframesByTick.firstEntry();
        String seed = "vector3_light|" + index + "|" + first.getKey() + "|" + light(first.getValue());
        return PREFIX + UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }

    // History actions write keyframes straight into the tracks. Settling the IDs in the entry itself, before it is
    // applied, also keeps them the same when it is redone.
    public static void prepare(EditorScene scene, EditorSceneHistoryEntry entry) {
        if (entry.redo().stream().noneMatch(action -> action instanceof EditorSceneHistoryAction.SetKeyframe set
                && light(set.keyframe()) != null)) return;
        List<TreeMap<Integer, Light>> tracks = new ArrayList<>();
        for (KeyframeTrack track : scene.keyframeTracks) {
            TreeMap<Integer, Light> lights = new TreeMap<>();
            track.keyframesByTick.forEach((tick, keyframe) -> {
                if (light(keyframe) != null) lights.put(tick, light(keyframe));
            });
            tracks.add(lights);
        }
        for (EditorSceneHistoryAction action : entry.redo()) {
            switch (action) {
                case EditorSceneHistoryAction.AddTrack add -> {
                    if (add.trackIndex() <= tracks.size()) tracks.add(add.trackIndex(), new TreeMap<>());
                }
                case EditorSceneHistoryAction.RemoveTrack remove -> {
                    if (remove.trackIndex() < tracks.size()) tracks.remove(remove.trackIndex());
                }
                case EditorSceneHistoryAction.RemoveKeyframe remove -> {
                    if (remove.trackIndex() < tracks.size()) tracks.get(remove.trackIndex()).remove(remove.tick());
                }
                case EditorSceneHistoryAction.SetKeyframe set -> {
                    CustomKeyframe<Light> added = keyframe(set.keyframe());
                    if (added != null && set.trackIndex() < tracks.size()) settle(added, set.tick(), set.trackIndex(), tracks);
                }
                default -> {}
            }
        }
    }

    private static void settle(CustomKeyframe<Light> added, int tick, int index, List<TreeMap<Integer, Light>> tracks) {
        TreeMap<Integer, Light> track = tracks.get(index);
        String id = added.value.id(), name = added.value.name();
        if (!track.isEmpty()) {
            Light own = track.firstEntry().getValue();
            id = own.id();
            if (name.isEmpty() && !track.containsKey(tick)) name = own.name();
        }
        if (id.isEmpty() || track.isEmpty() && used(id, tracks)) id = newId();
        added.value = added.value.withIdentity(id, name);
        track.put(tick, added.value);
    }

    private static boolean used(String id, List<TreeMap<Integer, Light>> tracks) {
        return tracks.stream().anyMatch(track -> track.values().stream().anyMatch(light -> light.id().equals(id)));
    }
}
