package ml.mypals.vectorthree.fb.editor;

import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiHoveredFlags;
import ml.mypals.vectorthree.mc.window.SecondWindow;
import net.minecraft.client.resources.language.I18n;

public final class DualWindow {
    private DualWindow() {}

    public static void renderMenu() {
        boolean supported = SecondWindow.supported();
        boolean open = SecondWindow.isOpen();
        if (!supported) ImGui.beginDisabled();
        if (ImGui.menuItem(I18n.get("vector3.dualwindow.title"), "", open)) {
            SecondWindow.request(!open);
        }
        if (!supported) ImGui.endDisabled();
        if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            ImGui.setTooltip(I18n.get(!supported ? "vector3.dualwindow.backend" : SecondWindow.failed() ? "vector3.dualwindow.failed" : "vector3.dualwindow.tooltip"));
        }
    }
}
