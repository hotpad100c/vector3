package ml.mypals.vectorthree.mc.light;

import ml.mypals.vectorthree.core.light.Light;
import ml.mypals.vectorthree.core.shape.ShapeMount;
import ml.mypals.vectorthree.mc.shape.ShapeMounts;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class LightParents {
    private LightParents() {}

    public static boolean hidden(Light light) {
        if (light.mount() != null) return ShapeMounts.resolve(light.mount()) == null;
        return light.hasParent() && ShapeTrackRegistry.hiddenByMount(light.parent());
    }

    public static Light toWorld(Light light) {
        if (!light.attached()) return light;
        return moved(light, transform(light.parent(), light.mount())).withParent("");
    }

    public static Light toLocal(Light world, Light attachment) {
        return toLocal(world, attachment.parent(), attachment.mount());
    }

    public static Light toLocal(Light world, String parent, @Nullable ShapeMount mount) {
        if (mount == null && (parent == null || parent.isEmpty())) return world.withParent("");
        Matrix4f matrix = transform(parent, mount);
        if (Math.abs(matrix.determinant()) < 1.0e-10f) return world.attachedTo(parent, mount);
        return moved(world, matrix.invert()).attachedTo(parent, mount);
    }

    private static Matrix4f transform(String parent, @Nullable ShapeMount mount) {
        if (mount == null) return ShapeTrackRegistry.worldTransformOrIdentity(parent);
        Matrix4f matrix = ShapeMounts.transform(mount);
        return matrix == null ? new Matrix4f() : matrix;
    }

    public static Light moved(Light light, Matrix4f matrix) {
        Vector3f position = matrix.transformPosition(light.position().toVector3f());
        Vector3f direction = matrix.transformDirection(light.direction().toVector3f());
        if (direction.lengthSquared() < 1.0e-10f) direction.set(light.direction().toVector3f());
        direction.normalize();
        Vector3f size = matrix.getScale(new Vector3f());
        float scale = (size.x + size.y + size.z) / 3;
        return light.placed(new Vec3(position.x, position.y, position.z), new Vec3(direction.x, direction.y, direction.z),
                scale > 1.0e-6f ? scale : 1);
    }
}
