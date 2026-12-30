package ml.mypals.vectorthree.mixin.minecraft;

import ml.mypals.vectorthree.mc.render.TextGlow;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Both 26.2 overloads reach this one before opening the render pass.
@Mixin(PreparedRenderType.class)
public class PreparedRenderTypeGlowMixin {
    @Inject(method = "drawFromBuffer(Lcom/mojang/blaze3d/buffers/GpuBuffer;Lcom/mojang/blaze3d/buffers/GpuBuffer;Lcom/mojang/blaze3d/IndexType;III)V",
            at = @At("HEAD"), cancellable = true)
    private void vector3$skipForeignInGlow(CallbackInfo ci) {
        if (TextGlow.isRouting() && !TextGlow.accepts(((PreparedRenderType) (Object) this).pipeline())) ci.cancel();
    }
}
