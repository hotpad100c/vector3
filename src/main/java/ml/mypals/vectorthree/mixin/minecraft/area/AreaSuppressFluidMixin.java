package ml.mypals.vectorthree.mixin.minecraft.area;

import com.mojang.blaze3d.vertex.VertexConsumer;
import ml.mypals.vectorthree.mc.shape.area.AreaSuppression;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LiquidBlockRenderer.class)
public class AreaSuppressFluidMixin {
    @Inject(method = "tesselate", at = @At("HEAD"), cancellable = true)
    private void vector3$suppressArea(BlockAndTintGetter level, BlockPos pos, VertexConsumer consumer, BlockState state,
            FluidState fluidState, CallbackInfo ci) {
        if (AreaSuppression.isSuppressed(pos)) ci.cancel();
    }
}
