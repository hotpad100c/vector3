package ml.mypals.vectorthree.mixin.minecraft;

import ml.mypals.vectorthree.mc.render.TextGlow;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelRenderer.class, priority = 2000)
public class LevelRendererTextGlowMixin {
    @Inject(method = "render", at = @At("RETURN"))
    private void vector3$compositeTextGlow(CallbackInfo ci) {
        TextGlow.composite();
    }
}
