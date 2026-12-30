package ml.mypals.vectorthree.mixin.rrk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.ryansrenderingkit.era.submit.SubmitTextRenderer;
import ml.mypals.ryansrenderingkit.shape.minecraftBuiltIn.TextShape;
import ml.mypals.vectorthree.mc.shape.text.FontTextShape;
import ml.mypals.vectorthree.mc.text.VanillaText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubmitTextRenderer.class, remap = false)
public class SubmitTextRendererMixin {
    /** RRK's vanilla outline uses 0.8x the text color; use the shape's configured outline color instead. */
    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lml/mypals/ryansrenderingkit/utils/Helpers;multiplyRGB(IF)I"))
    private int vector3$configuredOutlineColor(int color, float shade, Operation<Integer> original,
            @Local(argsOnly = true) TextShape shape) {
        return shape instanceof FontTextShape fontShape ? fontShape.outlineColor : original.call(color, shade);
    }

    // The glow pass: fill in its glow colour, or black to cut it out of the outline's glow; strength rides in the light.
    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitText(Lcom/mojang/blaze3d/vertex/PoseStack;FFLnet/minecraft/util/FormattedCharSequence;ZLnet/minecraft/client/gui/Font$DisplayMode;IIII)V"))
    private void vector3$glowText(SubmitNodeCollector submits, PoseStack pose, float x, float y, FormattedCharSequence text,
            boolean dropShadow, Font.DisplayMode mode, int light, int color, int background, int outline, Operation<Void> original) {
        VanillaText.Glow glow = VanillaText.glow;
        if (glow == null) {
            original.call(submits, pose, x, y, text, dropShadow, mode, light, color, background, outline);
            return;
        }
        FormattedCharSequence recolored = glow.fill() && glow.fillColor() == null ? text
                : sink -> text.accept((index, style, codepoint) -> sink.accept(index, style.withColor((TextColor) null), codepoint));
        original.call(submits, pose, x, y, recolored, false, mode, glow.strength(), VanillaText.glowFill(glow, color), 0, outline);
    }

    @Inject(method = "orient", at = @At("HEAD"))
    private void vector3$faceCameraOnly(TextShape shape, PoseStack poseStack, CallbackInfo ci) {
        if (shape.billBoardMode != TextShape.BillBoardMode.ALL) return;
        Matrix4f pose = poseStack.last().pose();
        Vector3f translation = pose.getTranslation(new Vector3f());
        Vector3f scale = pose.getScale(new Vector3f());
        pose.translation(translation).scale(scale);
        poseStack.last().normal().identity();
    }
}
