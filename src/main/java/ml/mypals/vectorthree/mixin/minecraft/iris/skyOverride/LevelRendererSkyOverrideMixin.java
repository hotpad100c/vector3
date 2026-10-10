package ml.mypals.vectorthree.mixin.minecraft.iris.skyOverride;

import ml.mypals.vectorthree.core.port.Ports;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// With the sky overridden to a flat colour, the sky and clouds are not drawn over it.
@Mixin(value = LevelRenderer.class, priority = 900)
public class LevelRendererSkyOverrideMixin {
    @Inject(method = {"renderSky", "renderClouds"}, at = @At("HEAD"), cancellable = true)
    private void vector3$noSky(CallbackInfo ci) {
        if (Ports.view().skyOverride() != null) ci.cancel();
    }
}
