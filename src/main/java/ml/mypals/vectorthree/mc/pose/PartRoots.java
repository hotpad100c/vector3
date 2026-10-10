package ml.mypals.vectorthree.mc.pose;

import ml.mypals.vectorthree.core.pose.EntityPose;
import ml.mypals.vectorthree.mixin.minecraft.pose.ModelPartAccessor;
import net.minecraft.client.model.geom.ModelPart;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 1.21.1 models keep no reference to the root part they were baked from, so the roots are noted as they are baked: a
 * root, and each of its direct children under the key the root holds it by. A part drawn on its own (a humanoid's
 * head, an arm) is then known to belong to that root.
 */
public final class PartRoots {
    public record Link(ModelPart root, String name) {}

    private static final Map<ModelPart, Link> LINKS = new WeakHashMap<>();

    private PartRoots() {}

    public static void register(ModelPart root) {
        LINKS.put(root, new Link(root, EntityPose.ROOT));
        ((ModelPartAccessor) (Object) root).vector3$children().forEach((name, child) -> LINKS.putIfAbsent(child, new Link(root, name)));
    }

    public static @Nullable Link link(ModelPart part) {
        return LINKS.get(part);
    }

    /** The root a part was baked under, or null for a part nothing is known about. */
    public static @Nullable ModelPart rootOf(ModelPart part) {
        Link link = LINKS.get(part);
        return link == null ? null : link.root();
    }
}
