package ml.mypals.vectorthree.mixin.minecraft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import ml.mypals.vectorthree.mc.text.VanillaText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.renderer.feature.TextFeatureRenderer$GlyphRenderer")
public class TextFeatureRendererGlowMixin {
    @WrapOperation(method = "acceptRenderable", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/font/TextRenderable;renderType(Lnet/minecraft/client/gui/Font$DisplayMode;)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType vector3$glowType(TextRenderable glyph, Font.DisplayMode mode, Operation<RenderType> original) {
        RenderType type = original.call(glyph, mode);
        return VanillaText.glow == null ? type : VanillaText.glowType(type, glyph, mode);
    }
}
