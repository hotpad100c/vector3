package ml.mypals.vectorthree.mc.pose;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * Where an entity's model part is right now, for mounting shapes and the camera on it. 1.21.1 renders entities
 * straight away, with no state to set a model up from, so the part is taken from the model as it was last drawn
 * for the entity (animated and posed, with the matrix it was drawn with) along its parent chain. An entity that
 * has not been drawn yet has no parts. Render thread only.
 */
public final class EntityParts {
    private EntityParts() {}

    /** The part names of the entity's model, root first, or empty when it has no posable model. */
    public static List<String> names(@Nullable Entity entity) {
        return EntityPoses.tree(entity).names();
    }

    /**
     * The part's frame in the world: its pivot, and its orientation with model space's upside-down flip taken out (an
     * unrotated part faces the way the entity does), without scale. Null if the entity has no such part.
     */
    public static @Nullable Matrix4f transform(Entity entity, String part, float partialTick) {
        PartRig drawn = EntityPoses.drawnRig(entity.getUUID());
        Matrix4f drawnMatrix = EntityPoses.seenMatrix(entity.getUUID());
        if (drawn == null || drawnMatrix == null || !drawn.tree().contains(part)) return null;
        PoseStack stack = new PoseStack();
        stack.last().pose().set(drawnMatrix);
        drawn.transform(part, stack, true);
        if (drawn.flipped()) stack.scale(-1, -1, 1);
        return world(entity, stack, partialTick);
    }

    private static Matrix4f world(Entity entity, PoseStack stack, float partialTick) {
        Matrix4f local = stack.last().pose();
        Vector3f pivot = local.transformPosition(new Vector3f());
        Quaternionf rotation = local.getNormalizedRotation(new Quaternionf());
        Vec3 at = entity.getPosition(partialTick);
        return new Matrix4f().translation((float) (at.x + pivot.x), (float) (at.y + pivot.y), (float) (at.z + pivot.z))
                .rotate(rotation);
    }
}
