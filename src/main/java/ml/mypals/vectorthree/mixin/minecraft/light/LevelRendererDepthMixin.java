package ml.mypals.vectorthree.mixin.minecraft.light;

import ml.mypals.vectorthree.mc.vfx.ScreenVFXRenderer;
import ml.mypals.vectorthree.mixin.minecraft.GameRendererInvoker;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The transparency chain of fabulous graphics ends by clearing the main target, depth included.
@Mixin(LevelRenderer.class)
public class LevelRendererDepthMixin {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/PostChain;process(F)V"))
    private void vector3$captureBeforeTransparency(DeltaTracker deltaTracker, boolean renderOutline, Camera camera,
            GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f viewMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        double fov = ((GameRendererInvoker) gameRenderer).vector3$fov(camera, deltaTracker.getGameTimeDeltaPartialTick(true), true);
        ScreenVFXRenderer.captureDepthEarly(projectionMatrix, gameRenderer.getProjectionMatrix(fov));
    }
}
