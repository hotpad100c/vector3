package ml.mypals.vectorthree.fb.timeline;

import com.moulberry.flashback.state.KeyframeTrack;
import imgui.moulberry90.ImGui;
import ml.mypals.vectorthree.core.timeline.TrackRows;
import ml.mypals.vectorthree.fb.clips.ClipKeyframeType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Dragging tracks and track groups up and down by their handles, in place of Flashback's own row-by-row swap. */
public final class TrackReorder {
    private static @Nullable KeyframeTrack grabbedTrack;
    private static @Nullable String grabbedGroup;
    private static float startY;
    private static @Nullable TrackCopy copy;

    private TrackReorder() {}

    public static void grab(KeyframeTrack track) {
        grabbedTrack = track;
        grabbedGroup = null;
        copy = null;
        startY = Timeline.mouseY();
    }

    /** Drags fresh copies, keeping their undo step on them; {@code rows} is how far the grabbed copy is below the mouse. */
    public static void grab(TrackCopy copied, KeyframeTrack track, int rows) {
        grab(track);
        copy = copied;
        startY += rows * TrackLayout.lineHeight();
    }

    public static void grab(String group) {
        grabbedTrack = null;
        grabbedGroup = group;
        copy = null;
        startY = Timeline.mouseY();
    }

    public static boolean active() {
        return grabbedTrack != null || grabbedGroup != null;
    }

    public static void frame() {
        if (!active()) return;
        if (!ImGui.isMouseDown(0)) {
            grabbedTrack = null;
            grabbedGroup = null;
            copy = null;
            return;
        }
        drag(1);
        drag(-1);
    }

    private static void drag(int direction) {
        float lineHeight = TrackLayout.lineHeight();
        while (true) {
            TrackRows rows = TrackGroups.rows(Timeline.scene());
            TrackRows.Step step = step(rows, direction);
            if (step == null || (Timeline.mouseY() - startY) * direction <= step.distance() * lineHeight / 2) return;
            startY += direction * step.distance() * lineHeight;
            apply(rows, step, lineHeight);
        }
    }

    private static @Nullable TrackRows.Step step(TrackRows rows, int direction) {
        List<KeyframeTrack> tracks = Timeline.scene().keyframeTracks;
        int pinned = !tracks.isEmpty() && tracks.getFirst().keyframeType == ClipKeyframeType.INSTANCE ? 1 : 0;
        if (grabbedGroup != null) return rows.moveGroup(grabbedGroup, direction, pinned);
        int grabbed = tracks.indexOf(grabbedTrack);
        Set<Integer> moving = new HashSet<>();
        if (TrackSelection.contains(grabbedTrack) && TrackSelection.size() > 1) {
            for (int i = pinned; i < tracks.size(); i++) if (TrackSelection.movable(tracks.get(i))) moving.add(i);
        } else {
            moving.add(grabbed);
        }
        return rows.moveTracks(moving, grabbed, direction, pinned);
    }

    private static void apply(TrackRows before, TrackRows.Step step, float lineHeight) {
        Timeline.upgradeToSceneWrite();
        List<KeyframeTrack> tracks = Timeline.scene().keyframeTracks;
        boolean single = Timeline.repositioningTrack() >= 0;
        List<KeyframeTrack> ordered = new ArrayList<>();
        for (int index : step.order()) ordered.add(tracks.get(index));
        tracks.clear();
        tracks.addAll(ordered);
        if (copy != null) copy.moved(Timeline.scene());
        TrackRows after = TrackLayout.refresh();
        for (int i = 0; i < tracks.size(); i++) {
            int from = before.rowOf(step.order().get(i)), to = after.rowOf(i);
            if (to != TrackRows.NONE && !(single && tracks.get(i) == grabbedTrack)) {
                tracks.get(i).animatedOffsetInUi += (from - to) * lineHeight;
            }
        }
        if (single) {
            Timeline.setRepositioningTrack(tracks.indexOf(grabbedTrack));
            Timeline.setDragStartMouseY(startY);
        }
        Timeline.clearKeyframeSelection();
        Timeline.state().markDirty();
    }
}
