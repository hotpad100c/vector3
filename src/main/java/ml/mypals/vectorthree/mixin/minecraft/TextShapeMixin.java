package ml.mypals.vectorthree.mixin.minecraft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.ryansrenderingkit.shape.minecraftBuiltIn.TextShape;
import ml.mypals.ryansrenderingkit.utils.Helpers;
import ml.mypals.vectorthree.core.shape.text.TextFormatting;
import ml.mypals.vectorthree.mc.shape.text.FontTextShape;
import ml.mypals.vectorthree.mc.text.VanillaText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TextShape.class, remap = false)
public class TextShapeMixin {
    @Inject(method = "getRenderMessages", at = @At("HEAD"), cancellable = true)
    private void vector3$parseStyledText(CallbackInfoReturnable<FormattedCharSequence[]> cir) {
        TextShape shape = (TextShape) (Object) this;
        cir.setReturnValue(TextFormatting.format(shape.contents,
                shape instanceof FontTextShape fontShape ? fontShape.font : "minecraft:default"));
    }

    @Inject(method = "enabled", at = @At("HEAD"), cancellable = true)
    private void vector3$honorVisibility(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(((TextShape) (Object) this).enabled);
    }

    /** RRK's vanilla outline uses 0.8x the text color; use the shape's configured outline color instead. */
    @Redirect(method = "drawInternal", at = @At(value = "INVOKE",
            target = "Lml/mypals/ryansrenderingkit/utils/Helpers;multiplyRGB(IF)I"))
    private int vector3$configuredOutlineColor(int color, float shade) {
        return (Object) this instanceof FontTextShape fontShape ? fontShape.outlineColor : Helpers.multiplyRGB(color, shade);
    }

    @Redirect(method = "drawInternal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;width(Ljava/lang/String;)I"))
    private int vector3$measureStyledText(Font font, String text) {
        return font.width(vector3$styled(text));
    }

    // The plain draw: styled text, and in the glow pass its glow colour, with the strength riding in the light.
    @WrapOperation(method = "drawInternal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I"))
    private int vector3$drawStyled(Font font, String text, float x, float y, int color, boolean shadow, Matrix4f pose,
            MultiBufferSource buffers, Font.DisplayMode mode, int background, int light, Operation<Integer> original) {
        FormattedCharSequence styled = vector3$styled(text);
        VanillaText.Glow glow = VanillaText.glow;
        if (glow == null) return font.drawInBatch(styled, x, y, color, shadow, pose, buffers, mode, background, light);
        return font.drawInBatch(vector3$recolor(styled, glow), x, y, VanillaText.glowFill(glow, color), false, pose, buffers,
                mode, 0, glow.strength());
    }

    // The outline draw, once per ring of a wide outline.
    @WrapOperation(method = "drawInternal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;drawInBatch8xOutline(Lnet/minecraft/util/FormattedCharSequence;FFIILorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void vector3$drawOutline(Font font, FormattedCharSequence text, float x, float y, int color, int outlineColor,
            Matrix4f pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        VanillaText.Glow glow = VanillaText.glow;
        FormattedCharSequence drawn = glow == null ? text : vector3$recolor(text, glow);
        int fill = glow == null ? color : VanillaText.glowFill(glow, color);
        int packedLight = glow == null ? light : glow.strength();
        float width = VanillaText.outlineWidth;
        int count = width == 1 ? 1 : Math.max(1, (int) Math.ceil(width));
        try {
            for (int ring = 1; ring <= count; ring++) {
                VanillaText.outlineScale = width == 1 ? 1 : width * ring / count;
                original.call(font, drawn, x, y, fill, outlineColor, pose, buffers, packedLight);
            }
        } finally {
            VanillaText.outlineScale = 1;
        }
    }

    @Inject(method = "beforeDraw(Lcom/mojang/blaze3d/vertex/PoseStack;FZ)V", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V"))
    private void vector3$faceCameraOnly(PoseStack poseStack, float deltaTime, boolean camSpace, CallbackInfo ci) {
        Matrix4f pose = poseStack.last().pose();
        Vector3f translation = pose.getTranslation(new Vector3f());
        Vector3f scale = pose.getScale(new Vector3f());
        pose.translation(translation).scale(scale);
        poseStack.last().normal().identity();
    }

    private FormattedCharSequence vector3$styled(String text) {
        TextShape shape = (TextShape) (Object) this;
        return TextFormatting.formatLine(text, shape instanceof FontTextShape fontShape ? fontShape.font : "minecraft:default");
    }

    // The glow pass: its fill colour, or black to cut the glyphs out of the outline's glow.
    private static FormattedCharSequence vector3$recolor(FormattedCharSequence text, VanillaText.Glow glow) {
        if (glow.fill() && glow.fillColor() == null) return text;
        return sink -> text.accept((index, style, codepoint) -> sink.accept(index, style.withColor((TextColor) null), codepoint));
    }
}
