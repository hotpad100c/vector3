package ml.mypals.vectorthree.mc.pose;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ml.mypals.vectorthree.mixin.minecraft.pose.LivingEntityRendererInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

public final class EntityParts {
    private EntityParts() {}

    public static List<String> names(@Nullable Entity entity) {
        return EntityPoses.tree(entity).names();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static @Nullable Matrix4f transform(Entity entity, String part, float partialTick) {
        EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        PoseStack stack = new PoseStack();
        // A rig set up when it is drawn (GeckoLib's bones) is where the entity last drew it, with no flipped model space.
        PartRig drawn = EntityPoses.drawnRig(entity.getUUID());
        Matrix4f drawnMatrix = EntityPoses.seenMatrix(entity.getUUID());
        if (drawn != null && drawnMatrix != null) {
            if (!drawn.tree().contains(part)) return null;
            stack.last().pose().set(drawnMatrix);
            drawn.transform(part, stack, true);
            return world(entity, stack, partialTick);
        }
        Model model;
        Object state;
        if (renderer instanceof LivingEntityRenderer living && entity instanceof LivingEntity) {
            model = living.getModel();
            LivingEntityRenderState livingState = (LivingEntityRenderState) living.createRenderState(entity, partialTick);
            state = livingState;
            stack.scale(livingState.scale, livingState.scale, livingState.scale);
            ((LivingEntityRendererInvoker) living).vector3$setupRotations(livingState, stack, livingState.bodyRot,
                    livingState.scale);
            stack.scale(-1, -1, 1);
            ((LivingEntityRendererInvoker) living).vector3$scale(livingState, stack);
            stack.translate(0, -1.501f, 0);
        } else if (renderer instanceof EnderDragonRenderer dragon) {
            model = ((EntityPoses.ModelOwner) dragon).vector3$poseModel();
            EnderDragonRenderState dragonState = (EnderDragonRenderState) renderer.createRenderState(entity, partialTick);
            state = dragonState;
            // As EnderDragonRenderer#submit: heading and pitch from its flight history, then into model space.
            float yRot = dragonState.getHistoricalPos(7).yRot();
            float pitch = (float) (dragonState.getHistoricalPos(5).y() - dragonState.getHistoricalPos(10).y());
            stack.mulPose(Axis.YP.rotationDegrees(-yRot));
            stack.mulPose(Axis.XP.rotationDegrees(pitch * 10));
            stack.translate(0, 0, 1);
            stack.scale(-1, -1, 1);
            stack.translate(0, -1.501f, 0);
        } else {
            Model<?> seen = EntityPoses.seenModel(renderer);
            Matrix4f matrix = EntityPoses.seenMatrix(entity.getUUID());
            if (seen == null || matrix == null) return null;
            model = seen;
            state = renderer.createRenderState(entity, partialTick);
            stack.last().pose().set(matrix);
        }
        PartRig rig = EntityPoses.rig(model);
        if (!rig.tree().contains(part)) return null;
        model.setupAnim(state);
        EntityPoses.afterSetupAnim(rig, state, false);

        rig.transform(part, stack, true);
        stack.scale(-1, -1, 1);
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
