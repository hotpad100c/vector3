package ml.mypals.vectorthree.fb.timeline;

import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.state.KeyframeTrack;
import imgui.moulberry90.ImGui;
import ml.mypals.vectorthree.core.timeline.TrackGroup;
import ml.mypals.vectorthree.core.timeline.TrackRows;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/** Where Flashback's own timeline code draws and finds each track, now that a track's index is not always its row. */
public final class TrackLayout {
    private static TrackRows rows = new TrackRows(List.of(), Set.of());
    private static int boxFirst, boxLast;
    private static @Nullable KeyframeTrack reveal;

    private TrackLayout() {}

    public static float lineHeight() {
        return ImGui.getTextLineHeightWithSpacing() + ImGui.getStyle().getItemSpacingY();
    }

    public static TrackRows refresh() {
        return rows = TrackGroups.rows(Timeline.scene());
    }

    public static float hiddenHeight() {
        if (Timeline.scene() == null) return 0;
        return (TrackGroups.rows(Timeline.scene()).count() - Timeline.scene().keyframeTracks.size()) * lineHeight();
    }

    public static int nextVisible(int track, int trackCount) {
        if (track == 0) refresh();
        while (track < trackCount && rows.rowOf(track) == TrackRows.NONE) track++;
        return track;
    }

    /** With some rows to spare, for tracks sliding into place while they are reordered. */
    public static boolean onScreen(float rowTop) {
        float margin = 3 * lineHeight();
        return rowTop + lineHeight() + margin >= ImGui.getWindowPosY()
                && rowTop - margin <= ImGui.getWindowPosY() + ImGui.getWindowHeight();
    }

    /** Flashback draws every track's keyframes, scrolled out of sight or not. */
    public static int nextOnScreen(int track, int trackCount, float rowsY) {
        int next = nextVisible(track, trackCount);
        while (next < trackCount && !onScreen(rowsY + 2 + rows.rowOf(next) * lineHeight())) next = nextVisible(next + 1, trackCount);
        return next;
    }

    public static void placeCursor(int track, float panelX, float panelY) {
        if (rows.headers().isEmpty()) return;
        int row = rows.rowOf(track);
        ImGui.setCursorScreenPos(panelX + 8, panelY + 6 + (row == TrackRows.NONE ? rows.count() : row) * lineHeight());
    }

    public static int rowShift(int track) {
        int row = rows.rowOf(track);
        return row == TrackRows.NONE ? 0 : row - track;
    }

    public static double clickedTrack(double row) {
        int track = refresh().trackAt((int) Math.max(0, row));
        return track == TrackRows.NONE ? Integer.MAX_VALUE : track;
    }

    public static void boxFrom(double row) {
        refresh();
        boxFirst = (int) row;
    }

    public static void boxTo(double row) {
        boxLast = (int) row;
    }

    public static boolean inBox(int track) {
        int row = rows.rowOf(track);
        return row != TrackRows.NONE && row >= boxFirst && row <= boxLast;
    }

    // The timeline itself never selects a folded track, so such a selection came from the scene window or the viewport.
    public static void revealSelection(float rowsTop) {
        if (reveal != null) {
            int row = rows.rowOf(Timeline.scene().keyframeTracks.indexOf(reveal));
            reveal = null;
            if (row != TrackRows.NONE) scrollTo(rowsTop + row * lineHeight());
        }
        for (SelectedKeyframes selected : List.copyOf(Timeline.selected())) {
            int index = selected.trackIndex();
            if (index < 0 || index >= Timeline.scene().keyframeTracks.size() || rows.rowOf(index) != TrackRows.NONE) continue;
            KeyframeTrack track = Timeline.scene().keyframeTracks.get(index);
            String group = TrackGroups.groupOf(Timeline.scene(), track);
            if (group == null) continue;
            setCollapsed(group, false);
            reveal = track;
        }
    }

    private static void scrollTo(float rowTop) {
        float above = rowTop - ImGui.getWindowPosY();
        float below = rowTop + lineHeight() - (ImGui.getWindowPosY() + ImGui.getWindowHeight());
        if (above < 0) ImGui.setScrollY(Math.max(0, ImGui.getScrollY() + above));
        else if (below > 0) ImGui.setScrollY(ImGui.getScrollY() + below);
    }

    public static void setCollapsed(String group, boolean collapsed) {
        Timeline.upgradeToSceneWrite();
        TrackGroup current = TrackGroups.find(Timeline.scene(), group);
        if (current == null || current.collapsed() == collapsed) return;
        TrackGroups.update(Timeline.scene(), group, value -> value.withCollapsed(collapsed));
        refresh();
        if (collapsed) {
            Timeline.selected().removeIf(selected -> rows.rowOf(selected.trackIndex()) == TrackRows.NONE);
            if (rows.rowOf(Timeline.editingTrack()) == TrackRows.NONE) Timeline.setEditing(-1, -1);
        }
        Timeline.state().markDirty();
    }
}
