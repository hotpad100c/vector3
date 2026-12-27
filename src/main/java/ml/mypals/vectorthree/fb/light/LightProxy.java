package ml.mypals.vectorthree.fb.light;

import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import ml.mypals.vectorthree.core.light.Light;
import ml.mypals.vectorthree.core.shape.ShapeState;
import ml.mypals.vectorthree.fb.custom.CustomKeyframe;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframe;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** A light seen as a shape, so the shape tools can move it: its local X and Y span an area light, and it shines along -Z. */
public final class LightProxy extends ShapeKeyframe {
    public static final String TYPE = "light";
    private static final double MARKER_SIZE = 0.25;

    private final CustomKeyframe<Light> source;
    private final Light light;

    public LightProxy(CustomKeyframe<Light> source) {
        super(state(source.value), InterpolationType.LINEAR);
        this.source = source;
        light = source.value;
    }

    public CustomKeyframe<Light> source() { return source; }
    public Light light(ShapeState edited) { return apply(light, edited); }
    public boolean current(CustomKeyframe<Light> keyframe) { return source == keyframe && light == keyframe.value; }

    public static ShapeState state(Light light) {
        Vector3f back = light.direction().toVector3f().negate();
        Vector3f right = right(light.direction()).toVector3f(), up = new Vector3f(back).cross(right);
        Vector3f euler = new Quaternionf().setFromNormalized(new Matrix3f(right, up, back)).getEulerAnglesXYZ(new Vector3f());
        Vec3 position = light.position();
        return ShapeState.create(TYPE, light.id(), position.x, position.y, position.z)
                .withTransform(position.x, position.y, position.z, (float) Math.toDegrees(euler.x),
                        (float) Math.toDegrees(euler.y), (float) Math.toDegrees(euler.z), 1, 1, 1)
                .withParent(light.parent()).withMount(light.mount()).withName(light.name());
    }

    public static Light apply(Light light, ShapeState edited) {
        ShapeState start = state(light);
        Vec3 direction = light.direction();
        if (edited.pitch() != start.pitch() || edited.yaw() != start.yaw() || edited.roll() != start.roll()) {
            Vector3f turned = new Vector3f(0, 0, -1).rotate(new Quaternionf().rotateXYZ((float) Math.toRadians(edited.pitch()),
                    (float) Math.toRadians(edited.yaw()), (float) Math.toRadians(edited.roll())));
            direction = new Vec3(turned.x, turned.y, turned.z);
        }
        boolean area = light.type() == Light.Type.AREA;
        double uniform = area ? 1 : (edited.scaleX() + edited.scaleY() + edited.scaleZ()) / 3;
        return light.shaped(new Vec3(edited.x(), edited.y(), edited.z()), direction, (float) (light.radius() * uniform),
                (float) (light.areaWidth() * (area ? edited.scaleX() : 1)),
                (float) (light.areaHeight() * (area ? edited.scaleY() : 1)),
                (float) (light.areaReach() * (area ? edited.scaleZ() : 1)), light.innerAngle(), light.outerAngle());
    }

    public static Vec3 right(Vec3 direction) {
        Vec3 right = direction.cross(new Vec3(0, 1, 0));
        return right.lengthSqr() < 1e-8 ? new Vec3(1, 0, 0) : right.normalize();
    }

    public static @Nullable List<Vec3> marker(ShapeState state, Vec3 center) {
        if (!state.shapeType().equals(TYPE)) return null;
        List<Vec3> corners = new ArrayList<>(8);
        for (int i = 0; i < 8; i++) {
            corners.add(center.add((i & 1) == 0 ? -MARKER_SIZE : MARKER_SIZE, (i & 2) == 0 ? -MARKER_SIZE : MARKER_SIZE,
                    (i & 4) == 0 ? -MARKER_SIZE : MARKER_SIZE));
        }
        return corners;
    }
}
