package ml.mypals.vectorthree.fb.timeline;

import com.moulberry.flashback.editor.keybinds.Keybinds;
import imgui.moulberry90.ImGui;
import imgui.moulberry90.ImGuiIO;
import imgui.moulberry90.flag.ImGuiPopupFlags;
import ml.mypals.vectorthree.core.timeline.WheelScroll;

public final class TrackScroll {
    private TrackScroll() {}

    public static void frame(boolean overflowing) {
        ImGuiIO io = ImGui.getIO();
        float wheel = io.getMouseWheel();
        // Drags remember where they started on screen, so the rows must not move under them.
        if (!overflowing || wheel == 0 || ImGui.isAnyMouseDown() || !ImGui.isWindowHovered()) return;
        if (io.getWantTextInput() || ImGui.isPopupOpen("", ImGuiPopupFlags.AnyPopup)) return;
        if (overTimeArea() && !scrollsTimeArea(io)) return;
        float rowHeight = ImGui.getTextLineHeightWithSpacing() + ImGui.getStyle().getItemSpacingY();
        ImGui.setScrollY(WheelScroll.target(ImGui.getScrollY(), ImGui.getScrollMaxY(), wheel, rowHeight, ImGui.getWindowHeight()));
    }

    private static boolean overTimeArea() {
        float x = Timeline.mouseX() - Timeline.x();
        return x > Timeline.middleX() && x < Timeline.width();
    }

    private static boolean scrollsTimeArea(ImGuiIO io) {
        return io.getKeyAlt() && !io.getKeyCtrl() && !io.getKeyShift() && !io.getKeySuper()
                && !Keybinds.TIMELINE_ZOOM_SCROLL.areAllModifiersDown() && !Keybinds.TIMELINE_MOVE_SCROLL.areAllModifiersDown();
    }
}
