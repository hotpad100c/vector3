package ml.mypals.vectorthree.fb.timeline;

import imgui.moulberry90.ImDrawList;
import ml.mypals.vectorthree.core.clips.Holds;
import ml.mypals.vectorthree.fb.clips.ClipProject;
import ml.mypals.vectorthree.fb.clips.FreezePairs;

public final class FreezeBands {
    public static final int FREEZE_TINT = 0x22C0C0C0;

    private FreezeBands() {}

    public static void draw(ImDrawList drawList, float x, float rowsY, float lineHeight) {
        Holds holds = FreezePairs.holds(Timeline.scene());
        if (holds.isEmpty()) return;
        float top = rowsY + 2 - ClipProject.band();
        float bottom = Math.max(rowsY + 2 + TrackGroups.rows(Timeline.scene()).count() * lineHeight, Timeline.y() + Timeline.height());
        float right = x + Timeline.width();
        for (Holds.Hold hold : holds.list()) {
            float start = Math.max(x, x + Timeline.xOf(hold.start()));
            float end = hold.open() ? right : Math.min(right, x + Timeline.xOf(hold.end()));
            if (end > start) drawList.addRectFilled(start, top, end, bottom, FREEZE_TINT);
        }
    }
}
