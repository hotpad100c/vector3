package ml.mypals.vectorthree.mixin.minecraft.iris;

import ml.mypals.vectorthree.mc.compat.IrisCompat;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import ml.mypals.ryansrenderingkit.utils.Helpers;
import ml.mypals.vectorthree.mc.render.ShapeExit;
import ml.mypals.vectorthree.mc.render.TextGlow;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Redirect RRK's feature dispatcher into the glow buffer while it draws glowing text.
 * <p>
 * Inside an EXIT portal the frame is also built with ImmediateState.isRenderingLevel cleared, as EXIT's own
 * batch does: every Iris widening check requires it, and widened vertices break vanilla translucent sorting.
 */
@Mixin(value = Helpers.class, remap = false)
public class HelpersIrisBypassMixin {
    @WrapOperation(method = "renderFeatures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;renderAllFeatures(Lnet/minecraft/client/renderer/SubmitNodeStorage;)V"))
    private static void vector3$buildWithVanillaFormats(FeatureRenderDispatcher dispatcher,
            SubmitNodeStorage submits, Operation<Void> original) {
        boolean bypass = ShapeExit.isRouting();
        boolean renderingLevel = IrisCompat.isRenderingLevel();
        var color = RenderSystem.outputColorTextureOverride;
        var depth = RenderSystem.outputDepthTextureOverride;
        try {
            if (bypass) IrisCompat.setRenderingLevel(false);
            if (TextGlow.isRouting()) {
                var target = TextGlow.prepareForDraw();
                RenderSystem.outputColorTextureOverride = target.getColorTextureView();
                RenderSystem.outputDepthTextureOverride = target.getDepthTextureView();
            }
            original.call(dispatcher, submits);
        } finally {
            if (bypass) IrisCompat.setRenderingLevel(renderingLevel);
            RenderSystem.outputColorTextureOverride = color;
            RenderSystem.outputDepthTextureOverride = depth;
        }
    }
}
