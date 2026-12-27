package ml.mypals.vectorthree.fb.light;

import ml.mypals.vectorthree.core.light.Light;
import ml.mypals.vectorthree.core.shape.ShapeState;
import ml.mypals.vectorthree.fb.multiedit.GroupTransform;
import ml.mypals.vectorthree.mc.light.LightRenderer;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

public final class LightPreview {
    private LightPreview() {}

    public static void apply(Collection<GroupTransform.Member> shown, Map<GroupTransform.Member, ShapeState> states) {
        Map<String, Light> lights = new HashMap<>();
        for (GroupTransform.Member member : shown) {
            ShapeState state = states.get(member);
            if (member.keyframe() instanceof LightProxy proxy) lights.put(state.shapeId(), proxy.light(state));
            else ShapeTrackRegistry.apply(state);
        }
        LightRenderer.preview(lights);
    }
}
