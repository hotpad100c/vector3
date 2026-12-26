package ml.mypals.vectorthree.fb.shape;

import com.mojang.blaze3d.platform.InputConstants;
import imgui.moulberry90.ImGui;
import ml.mypals.vectorthree.fb.editor.Preferences;

import java.util.HashSet;
import java.util.Set;

public enum GizmoMode {
    MOVE, ROTATE, SCALE, GEOMETRY;

    private static GizmoMode current = MOVE;
    private static GizmoMode pressedNow;
    private static boolean localSpace = Preferences.get("gizmo_local_space", false);
    private static final Set<Integer> held = new HashSet<>();

    public static GizmoMode current() {
        return current;
    }

    public static void set(GizmoMode mode) {
        current = mode;
    }

    public static boolean localSpace() {
        return localSpace;
    }

    public static void setLocalSpace(boolean local) {
        localSpace = local;
        Preferences.set("gizmo_local_space", local);
    }

    public static void pollShortcuts(boolean blocked) {
        boolean move = pressed(InputConstants.KEY_G);
        boolean scale = pressed(InputConstants.KEY_B);
        boolean rotate = pressed(InputConstants.KEY_R);
        boolean geometry = pressed(InputConstants.KEY_M);
        pressedNow = null;
        // A widget left active (a panel's tree row, a drag released elsewhere) must not take the keys from a mouse over the viewport.
        if (blocked || ImGui.getIO().getWantTextInput() || ImGui.isAnyItemActive() && !ShapeGizmoEditor.mouseInViewport()) return;
        GizmoMode requested = move ? MOVE : scale ? SCALE : rotate ? ROTATE : geometry ? GEOMETRY : null;
        pressedNow = requested;
        if (requested != null) current = requested;
    }

    public static GizmoMode pressedThisFrame() {
        return pressedNow;
    }

    private static boolean pressed(int key) {
        boolean down = InputConstants.isKeyDown(key);
        boolean wasDown = down ? !held.add(key) : held.remove(key);
        return down && !wasDown;
    }
}
