package ml.mypals.vectorthree.mixin.minecraft.area;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import java.util.Optional;
import java.util.OptionalDouble;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import ml.mypals.vectorthree.mc.shape.area.AreaShape;
import ml.mypals.vectorthree.mc.shape.model.TexturedObjShape;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class AreaMainPassMixin {
    @Inject(method = "submitFeatures", at = @At("HEAD"))
    private void vector3$submitAreas(LevelRenderState levelRenderState, SubmitNodeCollector collector, boolean bl,
            CallbackInfo ci) {
        ShapeTrackRegistry.updateMounts();
        AreaShape.beginFrame();
        TexturedObjShape.beginFrame();
        for (String shapeId : ShapeTrackRegistry.shapeIds()) {
            if (ShapeTrackRegistry.shape(shapeId) instanceof AreaShape area) {
                area.submitFrame(collector, levelRenderState.cameraRenderState);
            } else if (ShapeTrackRegistry.shape(shapeId) instanceof TexturedObjShape obj) {
                obj.submitFrame();
            }
        }
    }

    @Inject(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeSolid()V"))
    private void vector3$drawAreaOpaque(CallbackInfo ci) {
        if (!AreaShape.hasPrepared() && !TexturedObjShape.hasPrepared()) return;
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "vector3_solid", main.getColorTextureView(), Optional.empty(),
                main.useDepth ? main.getDepthTextureView() : null, OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            AreaShape.drawPreparedOpaque(pass);
            TexturedObjShape.drawPreparedOpaque(pass);
        }
    }

    @Inject(method = "lambda$addMainPass$0", at = @At(value = "INVOKE",shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucent()V"))
    private void vector3$drawAreaTranslucent(CallbackInfo ci) {
        AreaShape.drawPreparedTranslucent();
        TexturedObjShape.drawPreparedTranslucent();
    }
}
