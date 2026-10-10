package ml.mypals.vectorthree.fb.editor;

import imgui.moulberry90.ImGui;
import imgui.moulberry90.flag.ImGuiKey;

/** Flashback for 1.21.1 has no keybind registry, so vector3's few shortcuts are read off ImGui directly. */
public final class VectorKeybinds {
    public enum Keybind { HELP }

    public static final Keybind HELP = Keybind.HELP;

    private VectorKeybinds() {}

    public static boolean pressed(Keybind keybind) {
        return switch (keybind) {
            case HELP -> EditorInput.isShiftDown() && ImGui.isKeyPressed(ImGuiKey.Slash, false);
        };
    }
}
