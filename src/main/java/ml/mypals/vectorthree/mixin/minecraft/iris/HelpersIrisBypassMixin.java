package ml.mypals.vectorthree.mixin.minecraft.iris;

import ml.mypals.vectorthree.mc.compat.IrisCompat;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import ml.mypals.ryansrenderingkit.utils.Helpers;
import ml.mypals.vectorthree.mc.render.ShapeExit;
import ml.mypals.vectorthree.mc.render.TextGlow;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Helpers#renderFeatures — RRK's feature-dispatcher draw used by the EmptyMesh shapes — hardcodes
 * {@code gameRenderer.mainRenderTarget()}; glowing text points it at TextGlow's buffer instead.
 * <p>
 * Inside an EXIT portal the frame is also built with ImmediateState.isRenderingLevel cleared, as EXIT's own
 * batch does: every Iris widening check requires it, and widened vertices break vanilla translucent sorting.
 */
@Mixin(value = Helpers.class, remap = false)
public class HelpersIrisBypassMixin {
    @Redirect(method = "renderFeatures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;mainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
    private static RenderTarget vector3$redirectToGlowTarget(GameRenderer gameRenderer) {
        return TextGlow.isRouting() ? TextGlow.prepareForDraw() : gameRenderer.mainRenderTarget();
    }

    @WrapOperation(method = "renderFeatures", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"))
    private static FeatureRenderDispatcher.PreparedFrame vector3$buildWithVanillaFormats(FeatureRenderDispatcher dispatcher,
            SubmitNodeStorage submits, Operation<FeatureRenderDispatcher.PreparedFrame> original) {
        if (!ShapeExit.isRouting()) return original.call(dispatcher, submits);
        boolean renderingLevel = IrisCompat.isRenderingLevel();
        IrisCompat.setRenderingLevel(false);
        try {
            return original.call(dispatcher, submits);
        } finally {
            IrisCompat.setRenderingLevel(renderingLevel);
        }
    }
}
