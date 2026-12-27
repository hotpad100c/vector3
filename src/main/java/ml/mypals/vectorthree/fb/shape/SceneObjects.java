package ml.mypals.vectorthree.fb.shape;

import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import ml.mypals.vectorthree.core.light.Light;
import ml.mypals.vectorthree.core.shape.ShapeState;
import ml.mypals.vectorthree.fb.custom.CustomKeyframe;
import ml.mypals.vectorthree.fb.light.LightIdentity;
import ml.mypals.vectorthree.fb.light.LightKeyframeType;
import ml.mypals.vectorthree.fb.light.LightProxy;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** What the Scene window and the shape commands treat alike: shapes and lights. */
public final class SceneObjects {
    private SceneObjects() {}

    public static boolean holds(KeyframeType<?> type) {
        return type == ShapeKeyframeType.INSTANCE || type == LightKeyframeType.INSTANCE;
    }

    public static @Nullable String id(@Nullable Keyframe keyframe) {
        if (keyframe instanceof ShapeKeyframe shape) return shape.value == null ? null : shape.value.shapeId();
        Light light = LightIdentity.light(keyframe);
        return light == null ? null : light.id();
    }

    public static @Nullable ShapeState state(@Nullable Keyframe keyframe) {
        if (keyframe instanceof ShapeKeyframe shape) return shape.value;
        Light light = LightIdentity.light(keyframe);
        return light == null ? null : LightProxy.state(light);
    }

    static Keyframe renamed(Keyframe keyframe, String name) {
        Keyframe copy = keyframe.copy();
        CustomKeyframe<Light> light = LightIdentity.keyframe(copy);
        if (light != null) light.value = light.value.withName(name);
        else if (copy instanceof ShapeKeyframe shape) shape.value = shape.value.withName(name);
        return copy;
    }

    static Keyframe duplicated(Keyframe keyframe, Map<String, String> ids, String copyName) {
        Keyframe copy = keyframe.copy();
        CustomKeyframe<Light> light = LightIdentity.keyframe(copy);
        if (light != null) {
            Light value = light.value;
            light.value = value.withIdentity(ids.get(value.id()), value.name().isBlank() ? "" : copyName);
            if (ids.containsKey(value.parent())) light.value = light.value.withParent(ids.get(value.parent()));
        }
        return copy;
    }
}
