package ml.mypals.vectorthree.mixin.minecraft.area.sodium;

import ml.mypals.vectorthree.mc.shape.area.AreaSuppression;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// A face between the suppressed area and the world around it is always drawn, as if the area were not there.
@Mixin(value = BlockOcclusionCache.class, remap = false)
public class BlockOcclusionCacheMixin {
    @Inject(at = @At("HEAD"), method = "shouldDrawSide", cancellable = true)
    private void vector3$shouldDrawSide(BlockState selfState, BlockGetter view, BlockPos selfPos, Direction facing,
            CallbackInfoReturnable<Boolean> cir) {
        boolean renderThis = !AreaSuppression.isSuppressed(selfPos);
        boolean renderNeighbor = !AreaSuppression.isSuppressed(selfPos.relative(facing));
        if (renderThis != renderNeighbor) cir.setReturnValue(true);
    }
}
