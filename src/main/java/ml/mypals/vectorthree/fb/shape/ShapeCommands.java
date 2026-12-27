package ml.mypals.vectorthree.fb.shape;

import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.KeyframeTrack;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import ml.mypals.vectorthree.fb.prefab.PrefabGroups;
import ml.mypals.vectorthree.core.shape.ShapeState;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ShapeCommands {
    private ShapeCommands() {}

    public static Set<String> shapesIn(EditorScene scene, List<SelectedKeyframes> selection) {
        Set<String> shapes = new LinkedHashSet<>();
        for (SelectedKeyframes selected : selection) {
            if (selected.trackIndex() < 0 || selected.trackIndex() >= scene.keyframeTracks.size()) continue;
            KeyframeTrack track = scene.keyframeTracks.get(selected.trackIndex());
            selected.keyframeTicks().forEach(tick -> {
                String id = SceneObjects.id(track.keyframesByTick.get(tick));
                if (id != null) shapes.add(id);
            });
        }
        return shapes;
    }

    public static EditorSceneHistoryEntry delete(EditorScene scene, Set<String> shapes) {
        List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>();
        for (int index = 0; index < scene.keyframeTracks.size(); index++) {
            KeyframeTrack track = scene.keyframeTracks.get(index);
            if (!SceneObjects.holds(track.keyframeType)) continue;
            for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
                if (!shapes.contains(SceneObjects.id(entry.getValue()))) continue;
                redo.add(new EditorSceneHistoryAction.RemoveKeyframe(track.keyframeType, index, entry.getKey()));
                undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, entry.getKey(), entry.getValue().copy()));
            }
        }
        if (redo.isEmpty()) return null;
        return new EditorSceneHistoryEntry(undo, redo, I18n.get("vector3.history.delete_shapes", shapes.size()));
    }

    public static @Nullable EditorSceneHistoryEntry rename(EditorScene scene, String id, String name) {
        List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>();
        for (int index = 0; index < scene.keyframeTracks.size(); index++) {
            KeyframeTrack track = scene.keyframeTracks.get(index);
            for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
                if (!id.equals(SceneObjects.id(entry.getValue()))) continue;
                undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, entry.getKey(), entry.getValue().copy()));
                redo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, entry.getKey(),
                        SceneObjects.renamed(entry.getValue(), name)));
            }
        }
        return redo.isEmpty() ? null : new EditorSceneHistoryEntry(undo, redo, I18n.get("vector3.history.rename_object", name));
    }

    public record Duplicate(EditorSceneHistoryEntry entry, List<SelectedKeyframes> selection) {}

    public static Duplicate duplicate(EditorScene scene, Set<String> shapes) {
        Map<String, String> ids = newIds(shapes);
        List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>();
        List<SelectedKeyframes> selection = new ArrayList<>();
        int index = scene.keyframeTracks.size();
        for (Map.Entry<String, String> copy : ids.entrySet()) {
            IntOpenHashSet ticks = new IntOpenHashSet();
            List<EditorSceneHistoryAction> keyframes = new ArrayList<>();
            KeyframeType<?> type = null;
            for (KeyframeTrack track : scene.keyframeTracks) {
                if (!SceneObjects.holds(track.keyframeType)) continue;
                for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
                    if (!copy.getKey().equals(SceneObjects.id(entry.getValue()))) continue;
                    type = track.keyframeType;
                    Keyframe duplicate = entry.getValue() instanceof ShapeKeyframe shape ? copied(shape, ids)
                            : SceneObjects.duplicated(entry.getValue(), ids, copyName(SceneObjects.state(entry.getValue()).name()));
                    PrefabGroups.tag(duplicate, null);
                    keyframes.add(new EditorSceneHistoryAction.SetKeyframe(type, index, entry.getKey(), duplicate));
                    ticks.add(entry.getKey().intValue());
                }
            }
            if (keyframes.isEmpty()) continue;
            redo.add(new EditorSceneHistoryAction.AddTrack(type, index));
            redo.addAll(keyframes);
            undo.addFirst(new EditorSceneHistoryAction.RemoveTrack(type, index));
            selection.add(new SelectedKeyframes(type, index, ticks));
            index++;
        }
        if (redo.isEmpty()) return null;
        return new Duplicate(new EditorSceneHistoryEntry(undo, redo, I18n.get("vector3.history.duplicate_shapes", selection.size())),
                selection);
    }

    public static Map<String, String> newIds(Set<String> shapes) {
        Map<String, String> ids = new LinkedHashMap<>();
        for (String shape : shapes) ids.put(shape, "vector3:timeline/" + UUID.randomUUID());
        return ids;
    }

    public static ShapeKeyframe copied(ShapeKeyframe keyframe, Map<String, String> ids) {
        ShapeKeyframe copy = (ShapeKeyframe) keyframe.copy();
        copy.value = copied(keyframe.value, ids);
        return copy;
    }

    private static ShapeState copied(ShapeState state, Map<String, String> ids) {
        ShapeState copy = state.withIdentity(state.shapeType(), ids.get(state.shapeId()));
        String parent = state.parentShapeId();
        if (parent != null && ids.containsKey(parent)) copy = copy.withParent(ids.get(parent));
        if (state.name() != null && !state.name().isBlank()) copy = copy.withName(copyName(state.name()));
        return copy;
    }

    private static String copyName(@Nullable String name) {
        return name == null || name.isBlank() ? "" : I18n.get("vector3.shape.copy_name", name);
    }
}
