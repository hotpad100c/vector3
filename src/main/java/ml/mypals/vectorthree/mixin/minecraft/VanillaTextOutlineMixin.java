package ml.mypals.vectorthree.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import ml.mypals.vectorthree.mc.text.VanillaText;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The lambda of drawInBatch8xOutline (unmapped, so named by its intermediary id): each of the eight outline copies sits one shadow offset away; a ring of a wider outline sits further out.
@Mixin(Font.class)
public class VanillaTextOutlineMixin {
    @ModifyExpressionValue(method = "method_37297", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/font/GlyphInfo;getShadowOffset()F"))
    private float vector3$ringOffset(float offset) {
        return offset * VanillaText.outlineScale;
    }
}
