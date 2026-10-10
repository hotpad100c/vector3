package ml.mypals.vectorthree.mc.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import ml.mypals.vectorthree.core.Mod;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.renderer.ShaderInstance;

/** Core shaders vanilla render types need (the ones vector3 draws itself go through mc.gpu). */
public final class VectorShaders {
    private static ShaderInstance textGlow, textGlowGray;

    private VectorShaders() {}

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(Mod.id("text_glow"), DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, shader -> textGlow = shader);
            context.register(Mod.id("text_glow_gray"), DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, shader -> textGlowGray = shader);
        });
    }

    public static ShaderInstance textGlow() { return textGlow; }
    public static ShaderInstance textGlowGray() { return textGlowGray; }
}
