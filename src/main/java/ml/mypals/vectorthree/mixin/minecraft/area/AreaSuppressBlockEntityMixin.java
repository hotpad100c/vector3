package ml.mypals.vectorthree.mixin.minecraft.area;

import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.vectorthree.mc.shape.area.AreaSuppression;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderDispatcher.class)
public class AreaSuppressBlockEntityMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private <E extends BlockEntity> void vector3$suppressArea(E blockEntity, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, CallbackInfo ci) {
        if (AreaSuppression.isSuppressed(blockEntity.getBlockPos())) ci.cancel();
    }
}
