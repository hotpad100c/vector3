package ml.mypals.vectorthree.fb.expression;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.core.expression.lang.ExprError;
import ml.mypals.vectorthree.mc.expression.WidgetKeys;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ExpressionTargets {
    public record Target(String alias, String widget, boolean text, int size) {}

    private ExpressionTargets() {}

    public static List<Target> of(KeyframeTrack track) {
        if (track.keyframesByTick.isEmpty()) return List.of();
        Keyframe keyframe = track.keyframesByTick.firstEntry().getValue().copy();
        String namespace = References.namespace(track.keyframeType);
        Map<String, Object> captured = References.read(keyframe);
        List<Target> targets = new ArrayList<>();
        WidgetKeys.aliases(captured.keySet(), namespace).forEach((alias, key) -> {
            Object value = captured.get(key);
            int size = value instanceof float[] floats ? floats.length : value instanceof int[] ints ? ints.length : 1;
            targets.add(new Target(alias, WidgetKeys.stable(key, namespace), value instanceof String, size));
        });
        return targets;
    }

    public static @Nullable String check(String source, boolean text) {
        ExprError error = ExpressionRuntime.check(source, text);
        return error == null ? null : error.getMessage() + (error.position() >= 0 ? " (at character " + (error.position() + 1) + ")" : "");
    }
}
