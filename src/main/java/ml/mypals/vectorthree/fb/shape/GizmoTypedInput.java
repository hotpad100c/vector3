package ml.mypals.vectorthree.fb.shape;

import imgui.moulberry90.ImGui;
import com.mojang.blaze3d.platform.InputConstants;
import imgui.moulberry90.flag.ImGuiKey;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.sdl.SDLScancode;

import java.util.ArrayDeque;

public final class GizmoTypedInput {
    static final int[] DIGITS = {InputConstants.KEY_0, InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3,
            InputConstants.KEY_4, InputConstants.KEY_5, InputConstants.KEY_6, InputConstants.KEY_7, InputConstants.KEY_8,
            InputConstants.KEY_9};
    static final int[] PAD_DIGITS = {InputConstants.KEY_NUMPAD0, InputConstants.KEY_NUMPAD1, InputConstants.KEY_NUMPAD2,
            InputConstants.KEY_NUMPAD3, InputConstants.KEY_NUMPAD4, InputConstants.KEY_NUMPAD5, InputConstants.KEY_NUMPAD6,
            InputConstants.KEY_NUMPAD7, InputConstants.KEY_NUMPAD8, InputConstants.KEY_NUMPAD9};

    public enum Axis { NONE, X, Y, Z }

    public interface Target {
        Object identity();

        void begin();

        void preview(GizmoMode mode, Axis axis, double value);

        void restore();

        void commit();
    }

    private static final java.util.Set<Integer> HELD = new java.util.HashSet<>();

    // Read from the keyboard directly, like the G / R / B keys: ImGui is only fed the keyboard while one of its own windows
    // has focus, so it misses keys pressed right after clicking the viewport.
    private static boolean pressed(int key) {
        boolean down = InputConstants.isKeyDown(key);
        boolean wasDown = down ? !HELD.add(key) : HELD.remove(key);
        return down && !wasDown;
    }

    private GizmoMode mode;
    private Axis axis = Axis.NONE;
    private final StringBuilder text = new StringBuilder();
    private final ArrayDeque<Object> history = new ArrayDeque<>();
    private Target target;
    private Object identity;
    private boolean applied;

    public boolean active() {
        return mode != null;
    }

    public void frame(boolean inViewport, @Nullable Target target) {
        if (target == null) {
            end(false);
            return;
        }
        if (mode != null && !target.identity().equals(identity)) end(false);
        GizmoMode pressed = GizmoMode.pressedThisFrame();
        boolean modifier = ImGui.getIO().getKeyCtrl() || ImGui.getIO().getKeyAlt();
        if (pressed != null && pressed != GizmoMode.GEOMETRY && !modifier) {
            end(false);
            mode = pressed;
            this.target = target;
            identity = target.identity();
            target.begin();
            drain();
        }
        boolean typing = mode != null && inViewport && !ImGui.getIO().getWantTextInput();
        // Always sampled, so a key pressed while typing is blocked is not seen as new when it is unblocked.
        if (!typing) {
            drain();
            return;
        }
        boolean changed = keys();
        boolean escape = pressed(InputConstants.KEY_ESCAPE);
        boolean enter = pressed(InputConstants.KEY_RETURN) | pressed(InputConstants.KEY_NUMPADENTER);
        if (escape || ImGui.isMouseClicked(1)) {
            end(false);
            return;
        }
        if (enter || ImGui.isMouseClicked(0)) {
            end(true);
            return;
        }
        if (changed) preview();
        draw();
    }

    private boolean keys() {
        boolean changed = false;
        Axis picked = pressed(InputConstants.KEY_X) ? Axis.X : pressed(InputConstants.KEY_Y) ? Axis.Y
                : pressed(InputConstants.KEY_Z) ? Axis.Z : null;
        if (picked != null && picked != axis) {
            history.push(axis);
            axis = picked;
            changed = true;
        }
        for (int digit = 0; digit < 10; digit++) {
            boolean row = pressed(DIGITS[digit]), pad = pressed(PAD_DIGITS[digit]);
            if (row || pad) {
                text.append(digit);
                history.push('c');
                changed = true;
            }
        }
        boolean point = pressed(InputConstants.KEY_PERIOD) | pressed(SDLScancode.SDL_SCANCODE_KP_PERIOD);
        if (point && text.indexOf(".") < 0) {
            boolean lead = text.isEmpty() || text.toString().equals("-");
            text.append(lead ? "0." : ".");
            history.push(lead ? "0." : ".");
            changed = true;
        }
        if (pressed(InputConstants.KEY_MINUS) | pressed(SDLScancode.SDL_SCANCODE_KP_MINUS)) {
            toggleMinus();
            history.push('-');
            changed = true;
        }
        if (pressed(InputConstants.KEY_BACKSPACE) && !history.isEmpty()) {
            Object last = history.pop();
            if (last instanceof Axis before) axis = before;
            else if (last.equals('-')) toggleMinus();
            else if (last.equals("0.")) text.setLength(Math.max(0, text.length() - 2));
            else text.setLength(Math.max(0, text.length() - 1));
            changed = true;
        }
        return changed;
    }

    // Reads every key the input uses, so edges seen while typing is blocked are not replayed later.
    private static void drain() {
        int[] keys = {InputConstants.KEY_X, InputConstants.KEY_Y, InputConstants.KEY_Z, InputConstants.KEY_PERIOD, SDLScancode.SDL_SCANCODE_KP_PERIOD,
                InputConstants.KEY_MINUS, SDLScancode.SDL_SCANCODE_KP_MINUS, InputConstants.KEY_BACKSPACE, InputConstants.KEY_ESCAPE,
                InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER};
        for (int key : keys) pressed(key);
        for (int digit = 0; digit < 10; digit++) {
            pressed(DIGITS[digit]);
            pressed(PAD_DIGITS[digit]);
        }
    }

    private void toggleMinus() {
        if (!text.isEmpty() && text.charAt(0) == '-') text.deleteCharAt(0);
        else text.insert(0, '-');
    }

    private @Nullable Double number() {
        String value = text.toString();
        if (value.isEmpty() || value.equals("-") || value.equals("-.")) return null;
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void preview() {
        Double value = number();
        if (value == null) {
            if (applied) target.restore();
            applied = false;
            return;
        }
        applied = true;
        target.preview(mode, axis, value);
    }

    private void end(boolean apply) {
        if (mode == null) return;
        if (applied) {
            if (apply) target.commit();
            else target.restore();
        }
        mode = null;
        axis = Axis.NONE;
        text.setLength(0);
        history.clear();
        applied = false;
        target = null;
        identity = null;
    }

    private void draw() {
        String label = I18n.get(mode == GizmoMode.MOVE ? "vector3.gizmo.move"
                : mode == GizmoMode.ROTATE ? "vector3.gizmo.rotate" : "vector3.gizmo.scale");
        String shown = label + (axis == Axis.NONE ? "" : " " + axis) + (text.isEmpty() ? "" : " " + text);
        float x = ImGui.getIO().getMousePosX() + 18, y = ImGui.getIO().getMousePosY() + 18;
        var draw = ImGui.getForegroundDrawList();
        draw.addRectFilled(x - 4, y - 2, x + ImGui.calcTextSizeX(shown) + 4, y + ImGui.getTextLineHeight() + 2, 0xB0000000, 3);
        draw.addText(x, y, 0xFFFFFFFF, shown);
    }
}
