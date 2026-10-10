package ml.mypals.vectorthree.mixin.minecraft.area;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import ml.mypals.vectorthree.mc.shape.area.AreaOutlines;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The glow outline is only composited when some entity glows; an area outline asks for it the same way.
@Mixin(LevelRenderer.class)
public abstract class AreaOutlineMixin {
    @Shadow protected abstract boolean shouldShowEntityOutlines();

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/OutlineBufferSource;endOutlineBatch()V"))
    private void vector3$showAreaOutlines(CallbackInfo ci, @Local(ordinal = 3) LocalBooleanRef glowing) {
        if (AreaOutlines.consume() && shouldShowEntityOutlines()) glowing.set(true);
    }
}
