package ml.mypals.vectorthree.mixin.minecraft.area;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.vectorthree.mc.shape.area.AreaProjection;
import ml.mypals.vectorthree.mc.shape.area.AreaTintedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// An entity inside the source of an area with entity projection is drawn where the area shows its region instead.
@Mixin(LevelRenderer.class)
public class AreaProjectEntityMixin {
    @WrapOperation(method = "renderEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private <E extends Entity> void vector3$renderAtDestination(EntityRenderDispatcher dispatcher, E entity, double x,
            double y, double z, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light,
            Operation<Void> original) {
        AreaProjection.Projection projection = AreaProjection.forEntity(entity);
        if (projection == null) {
            original.call(dispatcher, entity, x, y, z, yaw, partialTick, poseStack, buffers, light);
            return;
        }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 dest = projection.map(camera.x + x, camera.y + y, camera.z + z);
        poseStack.pushPose();
        poseStack.translate(dest.x - camera.x, dest.y - camera.y, dest.z - camera.z);
        poseStack.mulPose(projection.linear());
        original.call(dispatcher, entity, 0.0, 0.0, 0.0, yaw, partialTick, poseStack,
                projection.translucent() ? new AreaTintedBuffers(buffers, projection.alpha()) : buffers, light);
        poseStack.popPose();
    }
}
