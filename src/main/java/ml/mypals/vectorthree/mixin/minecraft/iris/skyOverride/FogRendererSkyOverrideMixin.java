package ml.mypals.vectorthree.mixin.minecraft.iris.skyOverride;

import ml.mypals.vectorthree.core.port.Ports;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.systems.RenderSystem;

// The sky override replaces the colour the world is cleared and fogged with.
@Mixin(FogRenderer.class)
public class FogRendererSkyOverrideMixin {
    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void vector3$overrideSky(CallbackInfo ci) {
        var sky = Ports.view().skyOverride();
        if (sky == null) return;
        fogRed = sky.r();
        fogGreen = sky.g();
        fogBlue = sky.b();
        RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
    }
}
