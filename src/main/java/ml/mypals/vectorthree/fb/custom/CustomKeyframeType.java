package ml.mypals.vectorthree.fb.custom;

import com.moulberry.flashback.editor.ui.ReplayUI;
import com.google.gson.JsonObject;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.keyframe.handler.MinecraftKeyframeHandler;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

public abstract class CustomKeyframeType<T> implements KeyframeType<CustomKeyframe<T>> {
    private final String id;
    private final String nameKey;
    private final Class<T> valueType;

    protected CustomKeyframeType(String id, String nameKey, Class<T> valueType) {
        this.id = id;
        this.nameKey = nameKey;
        this.valueType = valueType;
    }

    protected abstract T createValue();

    protected abstract T edit(T value);

    protected abstract void apply(T value, KeyframeHandler handler);

    protected T lerp(T from, T to, double amount) {
        return amount < 0.5 ? from : to;
    }

    protected T smooth(T p0, T p1, T p2, T p3, float t1, float t2, float t3, float amount) {
        return lerp(p1, p2, amount);
    }

    protected T hermite(Map<Float, T> values, float tick) {
        TreeMap<Float, T> sorted = new TreeMap<>(values);
        Map.Entry<Float, T> before = sorted.floorEntry(tick);
        Map.Entry<Float, T> after = sorted.higherEntry(tick);
        if (before == null) before = sorted.firstEntry();
        if (after == null) return before.getValue();
        double amount = (tick - before.getKey()) / (after.getKey() - before.getKey());
        return lerp(before.getValue(), after.getValue(), Math.clamp(amount, 0, 1));
    }

    protected T sanitize(T value) {
        return value;
    }

    protected void written(JsonObject keyframe) {}

    protected JsonObject upgrade(JsonObject keyframe) {
        return keyframe;
    }

    protected CustomKeyframe<T> newKeyframe(T value, InterpolationType interpolation) {
        return new CustomKeyframe<>(this, value, interpolation);
    }

    public final @Nullable CustomKeyframe<T> keyframeOf(@Nullable Object value) {
        return valueType.isInstance(value) ? newKeyframe(valueType.cast(value), InterpolationType.getDefault()) : null;
    }

    protected String valueField() {
        return "value";
    }

    protected boolean drawOnTimeline(CustomKeyframe<T> keyframe, ImDrawList drawList, int size, float x, float y,
            int colour, float ticksPerPixel, float minX, float maxX, int tick, TreeMap<Integer, Keyframe> keyframes) {
        return false;
    }

    protected static KeyframeChange action(Consumer<KeyframeHandler> action) {
        return new CustomKeyframeChange(null, null, action);
    }

    @SuppressWarnings("unchecked")
    protected static <T> T valueOf(Keyframe keyframe) {
        return ((CustomKeyframe<T>) keyframe).value;
    }

    public final CustomKeyframe<T> defaultKeyframe() {
        return newKeyframe(createValue(), InterpolationType.getDefault());
    }

    public final KeyframeChange changeOf(T value) {
        return CustomKeyframeChange.of(this, value);
    }

    public Class<T> valueType() {
        return valueType;
    }

    @Override public String id() { return id; }
    @Override public String name() { return I18n.get(nameKey); }
    @Override public Class<? extends KeyframeChange> keyframeChangeType() { return CustomKeyframeChange.class; }

    // Every custom type shares CustomKeyframeChange, so Flashback's one-change-per-class rule has to be off.
    @Override public final boolean allowApplyingDuplicateKeyframeChanges() { return true; }

    // Other handlers (camera path previews, tickrate capture) sample keyframes at other ticks.
    @Override public boolean supportsHandler(KeyframeHandler handler) { return handler instanceof MinecraftKeyframeHandler; }

    @Override public @Nullable CustomKeyframe<T> createDirect() { return null; }

    @Override
    public KeyframeCreatePopup<CustomKeyframe<T>> createPopup() {
        @SuppressWarnings("unchecked") T[] draft = (T[]) new Object[]{createValue()};
        return () -> {
            draft[0] = edit(draft[0]);
            if (ImGui.button(I18n.get("vector3.keyframe_type.add")) || ReplayUI.consumeConfirm()) {
                return newKeyframe(draft[0], InterpolationType.getDefault());
            }
            ImGui.sameLine();
            if (ImGui.button(I18n.get("vector3.keyframe_type.cancel")) || ReplayUI.consumeCancel()) {
                ImGui.closeCurrentPopup();
            }
            return null;
        };
    }
}
