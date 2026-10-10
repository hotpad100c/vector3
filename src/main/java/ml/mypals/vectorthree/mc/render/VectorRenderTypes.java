package ml.mypals.vectorthree.mc.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/** Lives in a RenderType subclass for the protected state shards. */
public final class VectorRenderTypes extends RenderType {
    private static final Map<String, RenderType> TEXT_GLOW = new HashMap<>();

    private VectorRenderTypes() {
        super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
    }

    /** Vanilla text with the glow shader: tested against the scene depth like the text, but never writing it. */
    public static RenderType textGlow(ResourceLocation texture, boolean grayscale, Font.DisplayMode mode) {
        return TEXT_GLOW.computeIfAbsent(texture + "|" + grayscale + "|" + mode, key -> {
            CompositeState.CompositeStateBuilder state = CompositeState.builder()
                    .setShaderState(new ShaderStateShard(grayscale ? VectorShaders::textGlowGray : VectorShaders::textGlow))
                    .setTextureState(new TextureStateShard(texture, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE);
            switch (mode) {
                case SEE_THROUGH -> state.setDepthTestState(NO_DEPTH_TEST);
                case POLYGON_OFFSET -> state.setLayeringState(POLYGON_OFFSET_LAYERING);
                default -> { }
            }
            return RenderType.create("vector3_text_glow", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                    VertexFormat.Mode.QUADS, 786432, false, true, state.createCompositeState(false));
        });
    }
}
