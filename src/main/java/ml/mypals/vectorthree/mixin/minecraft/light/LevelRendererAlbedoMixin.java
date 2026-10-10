package ml.mypals.vectorthree.mixin.minecraft.light;

import ml.mypals.vectorthree.mc.light.AlbedoCapture;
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

@Mixin(LevelRenderer.class)
public class LevelRendererAlbedoMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void vector3$beginAlbedo(DeltaTracker deltaTracker, boolean renderOutline, Camera camera, GameRenderer gameRenderer,
            LightTexture lightTexture, Matrix4f viewMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        AlbedoCapture.begin(viewMatrix);
        ml.mypals.vectorthree.mc.vfx.ScreenVFXRenderer.beginLevel();
    }
}
