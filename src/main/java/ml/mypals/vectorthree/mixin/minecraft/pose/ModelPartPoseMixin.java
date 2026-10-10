package ml.mypals.vectorthree.mixin.minecraft.pose;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ml.mypals.vectorthree.mc.pose.EntityPoses;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The first part of a model that is drawn for an entity: the model has been set up, and is about to be drawn.
@Mixin(ModelPart.class)
public class ModelPartPoseMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("HEAD"))
    private void vector3$partDrawn(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color, CallbackInfo ci) {
        EntityPoses.partDrawn((ModelPart) (Object) this, poseStack);
    }
}
