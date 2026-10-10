package ml.mypals.vectorthree.mixin.minecraft.area;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ml.mypals.vectorthree.mc.shape.area.AreaSuppression;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelBlockRenderer.class)
public class AreaSuppressBlockMixin {
    @Inject(method = "tesselateBlock", at = @At("HEAD"), cancellable = true)
    private void vector3$suppressArea(BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            PoseStack poseStack, VertexConsumer consumer, boolean checkSides, RandomSource random, long seed, int overlay,
            CallbackInfo ci) {
        if (AreaSuppression.isSuppressed(pos)) ci.cancel();
    }
}
