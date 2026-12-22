package ml.mypals.vectorthree.mixin.minecraft;

import ml.mypals.ryansrenderingkit.shape.minecraftBuiltIn.TextShape;
import ml.mypals.vectorthree.core.shape.text.TextFormatting;
import ml.mypals.vectorthree.mc.shape.text.FontTextShape;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TextShape.class, remap = false)
public class TextShapeMixin {
    @Inject(method = "getRenderMessages", at = @At("HEAD"), cancellable = true)
    private void vector3$parseStyledText(CallbackInfoReturnable<FormattedCharSequence[]> cir) {
        TextShape shape = (TextShape) (Object) this;
        cir.setReturnValue(TextFormatting.format(shape.contents,
                shape instanceof FontTextShape fontShape ? fontShape.font : "minecraft:default"));
    }
}
