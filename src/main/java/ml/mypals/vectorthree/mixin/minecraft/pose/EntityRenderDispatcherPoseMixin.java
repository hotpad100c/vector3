package ml.mypals.vectorthree.mixin.minecraft.pose;

import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.vectorthree.mc.pose.EntityPoses;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Marks which entity is being drawn, so the models drawn for it can be told from other models (see EntityPoses).
@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherPoseMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private <E extends Entity> void vector3$beginDraw(E entity, double x, double y, double z, float yaw, float partialTick,
            PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        Matrix4f origin = new Matrix4f(poseStack.last().pose()).translate((float) x, (float) y, (float) z);
        EntityPoses.beginEntityDraw(entity, origin, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    @Inject(method = "render", at = @At("RETURN"))
    private <E extends Entity> void vector3$endDraw(E entity, double x, double y, double z, float yaw, float partialTick,
            PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        EntityPoses.endEntityDraw();
    }
}
