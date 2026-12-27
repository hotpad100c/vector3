package ml.mypals.vectorthree.fb.timeline;

import ml.mypals.vectorthree.core.timeline.TrackRows;
import ml.mypals.vectorthree.fb.clips.ClipKeyframeType;
import ml.mypals.vectorthree.fb.prefab.PrefabGroups;
import ml.mypals.vectorthree.fb.shape.ShapeCommands;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframe;
import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.KeyframeTrack;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import ml.mypals.vectorthree.fb.skip.SkipKeyframeType;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.IntUnaryOperator;

public final class TrackMove {
    public record Plan(Map<Integer, Integer> targets, int trackCount, boolean valid) {
        public boolean creates(int target) {
            return target >= trackCount;
        }
    }

    private TrackMove() {}

    public static @Nullable Plan plan(EditorScene scene, List<SelectedKeyframes> selection, int rowDelta,
            @Nullable IntUnaryOperator retime) {
        if (rowDelta == 0 || selection.isEmpty()) return null;
        int count = scene.keyframeTracks.size();
        TrackRows rows = TrackGroups.rows(scene);
        Set<Long> moving = new HashSet<>();
        for (SelectedKeyframes selected : selection) {
            for (int tick : selected.keyframeTicks()) moving.add(key(selected.trackIndex(), tick));
        }
        boolean valid = true;
        Map<Integer, Integer> raw = new LinkedHashMap<>();
        for (SelectedKeyframes selected : selection) {
            int source = selected.trackIndex(), row = rows.rowOf(source);
            if (row == TrackRows.NONE) return null;
            int beyond = row + rowDelta - rows.count();
            int target = beyond >= 0 ? count + beyond : rows.trackAt(row + rowDelta);
            KeyframeType<?> type = scene.keyframeTracks.get(source).keyframeType;
            if (target < 0 || type == ClipKeyframeType.INSTANCE) {
                valid = false;
            } else if (target < count) {
                KeyframeTrack targetTrack = scene.keyframeTracks.get(target);
                if (targetTrack.keyframeType != type) {
                    valid = false;
                } else if (retime != null) {
                    for (int tick : selected.keyframeTicks()) {
                        int to = retime.applyAsInt(tick);
                        if (targetTrack.keyframesByTick.containsKey(to) && !moving.contains(key(target, to))) valid = false;
                    }
                }
            } else if (type == SkipKeyframeType.INSTANCE || type == ml.mypals.vectorthree.fb.loop.LoopKeyframeType.INSTANCE) {
                valid = false;
            }
            raw.put(source, target);
        }
        TreeSet<Integer> created = new TreeSet<>();
        raw.values().forEach(target -> { if (target >= count) created.add(target); });
        Map<Integer, Integer> compact = new LinkedHashMap<>();
        List<Integer> order = new ArrayList<>(created);
        raw.forEach((source, target) -> compact.put(source, target >= count ? count + order.indexOf(target) : target));
        return new Plan(compact, count, valid);
    }

    public static EditorSceneHistoryEntry entry(EditorScene scene, List<SelectedKeyframes> selection, Plan plan,
            IntUnaryOperator retime, List<SelectedKeyframes> movedSelection) {
        List<EditorSceneHistoryAction> redo = new ArrayList<>(), undo = new ArrayList<>();
        List<EditorSceneHistoryAction> redoSets = new ArrayList<>(), undoSets = new ArrayList<>();
        List<EditorSceneHistoryAction> undoCovered = new ArrayList<>();
        TreeSet<Integer> newTracks = new TreeSet<>();
        Set<Long> moving = new HashSet<>();
        for (SelectedKeyframes selected : selection) {
            for (int tick : selected.keyframeTicks()) moving.add(key(selected.trackIndex(), tick));
        }
        for (SelectedKeyframes selected : selection) {
            int source = selected.trackIndex(), target = plan.targets().get(source);
            KeyframeTrack sourceTrack = scene.keyframeTracks.get(source);
            KeyframeType<?> type = sourceTrack.keyframeType;
            KeyframeTrack targetTrack = plan.creates(target) ? null : scene.keyframeTracks.get(target);
            if (targetTrack == null) newTracks.add(target);
            IntSet movedTicks = new IntOpenHashSet();
            for (int from : selected.keyframeTicks()) {
                Keyframe keyframe = sourceTrack.keyframesByTick.get(from);
                if (keyframe == null) continue;
                int to = retime.applyAsInt(from);
                movedTicks.add(to);
                redo.add(new EditorSceneHistoryAction.RemoveKeyframe(type, source, from));
                redoSets.add(new EditorSceneHistoryAction.SetKeyframe(type, target, to, keyframe.copy()));
                undo.add(new EditorSceneHistoryAction.RemoveKeyframe(type, target, to));
                undoSets.add(new EditorSceneHistoryAction.SetKeyframe(type, source, from, keyframe.copy()));
                Keyframe covered = targetTrack == null ? null : targetTrack.keyframesByTick.get(to);
                if (covered != null && !moving.contains(key(target, to))) {
                    undoCovered.add(new EditorSceneHistoryAction.SetKeyframe(type, target, to, covered.copy()));
                }
            }
            movedSelection.add(new SelectedKeyframes(type, target, movedTicks));
        }
        List<EditorSceneHistoryAction> fullRedo = new ArrayList<>();
        for (int index : newTracks) {
            int source = sourceOf(plan, index);
            fullRedo.add(new EditorSceneHistoryAction.AddTrack(scene.keyframeTracks.get(source).keyframeType, index));
        }
        fullRedo.addAll(redo);
        fullRedo.addAll(redoSets);
        undo.addAll(undoSets);
        undo.addAll(undoCovered);
        for (int index : newTracks.descendingSet()) {
            int source = sourceOf(plan, index);
            undo.add(new EditorSceneHistoryAction.RemoveTrack(scene.keyframeTracks.get(source).keyframeType, index));
        }
        return new EditorSceneHistoryEntry(undo, fullRedo, I18n.get("vector3.history.move_to_track"));
    }

    private static int sourceOf(Plan plan, int target) {
        for (Map.Entry<Integer, Integer> entry : plan.targets().entrySet()) {
            if (entry.getValue() == target) return entry.getKey();
        }
        throw new IllegalStateException("No source for track " + target);
    }

    public static Plan inPlace(EditorScene scene, List<SelectedKeyframes> selection) {
        Map<Integer, Integer> targets = new LinkedHashMap<>();
        for (SelectedKeyframes selected : selection) targets.put(selected.trackIndex(), selected.trackIndex());
        return new Plan(targets, scene.keyframeTracks.size(), true);
    }

    public static @Nullable EditorSceneHistoryEntry copyEntry(EditorScene scene, List<SelectedKeyframes> selection, Plan plan,
            IntUnaryOperator retime, @Nullable String group, List<SelectedKeyframes> copiedSelection) {
        List<EditorSceneHistoryAction> redo = new ArrayList<>(), undo = new ArrayList<>(), undoCovered = new ArrayList<>();
        TreeSet<Integer> newTracks = new TreeSet<>();
        for (SelectedKeyframes selected : selection) {
            int source = selected.trackIndex(), target = plan.targets().get(source);
            KeyframeTrack sourceTrack = scene.keyframeTracks.get(source);
            KeyframeTrack targetTrack = plan.creates(target) ? null : scene.keyframeTracks.get(target);
            if (targetTrack == null) newTracks.add(target);
            IntSet copiedTicks = new IntOpenHashSet();
            for (int from : selected.keyframeTicks()) {
                Keyframe keyframe = sourceTrack.keyframesByTick.get(from);
                int to = retime.applyAsInt(from);
                if (keyframe == null || target == source && to == from) continue;
                Keyframe copy = keyframe.copy();
                PrefabGroups.tag(copy, group);
                redo.add(new EditorSceneHistoryAction.SetKeyframe(sourceTrack.keyframeType, target, to, copy));
                undo.add(new EditorSceneHistoryAction.RemoveKeyframe(sourceTrack.keyframeType, target, to));
                Keyframe covered = targetTrack == null ? null : targetTrack.keyframesByTick.get(to);
                if (covered != null) {
                    undoCovered.add(new EditorSceneHistoryAction.SetKeyframe(sourceTrack.keyframeType, target, to, covered.copy()));
                }
                copiedTicks.add(to);
            }
            if (!copiedTicks.isEmpty()) copiedSelection.add(new SelectedKeyframes(sourceTrack.keyframeType, target, copiedTicks));
        }
        if (redo.isEmpty()) return null;
        List<EditorSceneHistoryAction> fullRedo = new ArrayList<>();
        for (int index : newTracks) {
            fullRedo.add(new EditorSceneHistoryAction.AddTrack(scene.keyframeTracks.get(sourceOf(plan, index)).keyframeType, index));
        }
        fullRedo.addAll(redo);
        undo.addAll(undoCovered);
        for (int index : newTracks.descendingSet()) {
            undo.add(new EditorSceneHistoryAction.RemoveTrack(scene.keyframeTracks.get(sourceOf(plan, index)).keyframeType, index));
        }
        return new EditorSceneHistoryEntry(undo, fullRedo, I18n.get("vector3.history.copy_keyframes", redo.size()));
    }

    /** Copies the source tracks, in order, to the tracks from {@code at} on. */
    public static EditorSceneHistoryEntry copyTracks(EditorScene scene, List<Integer> sources, int at) {
        Set<String> shapes = new LinkedHashSet<>();
        for (int source : sources) {
            for (Keyframe keyframe : scene.keyframeTracks.get(source).keyframesByTick.values()) {
                if (keyframe instanceof ShapeKeyframe shape) shapes.add(shape.value.shapeId());
            }
        }
        Map<String, String> ids = ShapeCommands.newIds(shapes);
        List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>(), sets = new ArrayList<>();
        for (int i = 0; i < sources.size(); i++) {
            KeyframeTrack track = scene.keyframeTracks.get(sources.get(i));
            int target = at + i;
            redo.add(new EditorSceneHistoryAction.AddTrack(track.keyframeType, target));
            undo.addFirst(new EditorSceneHistoryAction.RemoveTrack(track.keyframeType, target));
            for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
                Keyframe copy = entry.getValue() instanceof ShapeKeyframe shape
                        ? ShapeCommands.copied(shape, ids) : entry.getValue().copy();
                PrefabGroups.tag(copy, null);
                sets.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, target, entry.getKey(), copy));
            }
        }
        redo.addAll(sets);
        return new EditorSceneHistoryEntry(undo, redo, sources.size() == 1
                ? I18n.get("vector3.history.copy_track") : I18n.get("vector3.history.copy_tracks", sources.size()));
    }

    /** The same copy with its tracks at other places, by the place each has in the given entry. */
    public static EditorSceneHistoryEntry relocateCopies(EditorSceneHistoryEntry entry, Map<Integer, Integer> places) {
        TreeMap<Integer, KeyframeType<?>> tracks = new TreeMap<>();
        List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>(), sets = new ArrayList<>();
        for (EditorSceneHistoryAction action : entry.redo()) {
            if (action instanceof EditorSceneHistoryAction.AddTrack add) {
                tracks.put(places.get(add.trackIndex()), add.type());
            } else if (action instanceof EditorSceneHistoryAction.SetKeyframe set) {
                sets.add(new EditorSceneHistoryAction.SetKeyframe(set.type(), places.get(set.trackIndex()), set.tick(), set.keyframe()));
            }
        }
        tracks.forEach((index, type) -> {
            redo.add(new EditorSceneHistoryAction.AddTrack(type, index));
            undo.addFirst(new EditorSceneHistoryAction.RemoveTrack(type, index));
        });
        redo.addAll(sets);
        return new EditorSceneHistoryEntry(undo, redo, entry.description());
    }

    private static long key(int track, int tick) {
        return ((long) track << 32) | (tick & 0xFFFFFFFFL);
    }
}
