package ml.mypals.vectorthree.mixin.minecraft;

import ml.mypals.vectorthree.core.port.FrameHooks;
import ml.mypals.vectorthree.mc.camera.EditorOverlays;
import ml.mypals.vectorthree.mc.camera.PreviewPass;
import com.llamalad7.mixinextras.sugar.Local;
import ml.mypals.vectorthree.mc.vfx.ScreenVFXRenderer;
import ml.mypals.vectorthree.mc.render.ScreenLayer;
import ml.mypals.vectorthree.mc.shape.particle.ParticleEmitters;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void vector3$cameraPreview(CallbackInfo ci) {
        ParticleEmitters.frame();
        PreviewPass.bind((GameRenderer) (Object) this);
        FrameHooks.runBeforeFrame();
        EditorOverlays.hideForExport();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void vector3$restoreOverlays(CallbackInfo ci) {
        EditorOverlays.restoreAfterExport();
    }

    // Once the level is drawn, before the hand clears the depth.
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
    private void vector3$captureDepth(DeltaTracker deltaTracker, CallbackInfo ci, @Local(ordinal = 0) Matrix4f projectionMatrix,
                                      @Local Camera camera) {
        GameRenderer renderer = (GameRenderer) (Object) this;
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        double fov = ((GameRendererInvoker) renderer).vector3$fov(camera, partialTick, true);
        ScreenVFXRenderer.captureDepth(projectionMatrix, renderer.getProjectionMatrix(fov));
    }

    @Inject(method = "render", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void vector3$fade(CallbackInfo ci) {
        ScreenVFXRenderer.renderEffects();
        ScreenLayer.render();
        ScreenVFXRenderer.renderFade();
    }
}
