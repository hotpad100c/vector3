package ml.mypals.vectorthree.mixin.minecraft.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import ml.mypals.ryansrenderingkit.shape.Shape;
import ml.mypals.ryansrenderingkit.shape.minecraftBuiltIn.BlockShape;
import ml.mypals.ryansrenderingkit.shape.minecraftBuiltIn.EntityShape;
import ml.mypals.ryansrenderingkit.shape.minecraftBuiltIn.ItemShape;
import ml.mypals.ryansrenderingkit.shape.minecraftBuiltIn.TextShape;
import ml.mypals.vectorthree.mc.render.ShapeExit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Text always goes through the EXIT channel like the other shapes. Item/block/entity shapes opt in per
 * shape (ShapeState#bypassShaders, handed over through Shape#customData); otherwise the shader pack shades them
 * in the main target.
 */
@Mixin(value = {ItemShape.class, BlockShape.class, EntityShape.class, TextShape.class}, remap = false)
public class BuiltInShapeIrisBypassMixin {
    @WrapOperation(method = "drawInternal", at = @At(value = "INVOKE",
            target = "Lml/mypals/ryansrenderingkit/utils/Helpers;renderFeatures(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/renderer/SubmitNodeStorage;)V"))
    private void vector3$renderIntoBypassTarget(Minecraft mc, SubmitNodeStorage submits, Operation<Void> original) {
        Shape self = (Shape) (Object) this;
        if (self instanceof TextShape || Boolean.TRUE.equals(self.customData.get(ShapeExit.SHAPE_FLAG))) {
            ShapeExit.portal(() -> original.call(mc, submits));
        } else {
            original.call(mc, submits);
        }
    }
}
