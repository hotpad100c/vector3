package ml.mypals.vectorthree.mc.text;

import ml.mypals.vectorthree.mc.render.VectorRenderTypes;
import ml.mypals.vectorthree.mixin.minecraft.CompositeRenderTypeAccessor;
import ml.mypals.vectorthree.mixin.minecraft.CompositeStateAccessor;
import ml.mypals.vectorthree.mixin.minecraft.TextureStateShardAccessor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public final class VanillaText {
    /** Strength in eighths rides in the packed light, which the glow shader reads back from UV2. */
    public record Glow(boolean fill, @Nullable Integer fillColor, int strength) {}

    public static @Nullable Glow glow;
    public static float outlineWidth = 1;
    public static float outlineScale = 1;

    private static final Map<RenderType, RenderType> GLOW_TYPES = new HashMap<>();

    private VanillaText() {}

    public static int glowFill(Glow glow, int argb) {
        int alpha = argb >>> 24;
        if (!glow.fill()) return alpha << 24;
        if (glow.fillColor() == null) return argb;
        return (alpha * (glow.fillColor() >>> 24) / 255) << 24 | (glow.fillColor() & 0xFFFFFF);
    }

    /** The glow-shader twin of one of a glyph set's render types, or null when it isn't a plain textured text type. */
    public static @Nullable RenderType glowType(GlyphRenderTypes types, Font.DisplayMode mode) {
        Glow active = glow;
        glow = null;
        RenderType original;
        try {
            original = types.select(mode);
        } finally {
            glow = active;
        }
        if (GLOW_TYPES.containsKey(original)) return GLOW_TYPES.get(original);
        ResourceLocation texture = texture(original);
        RenderType glow = texture == null ? null
                : VectorRenderTypes.textGlow(texture, original.toString().contains("text_intensity"), mode);
        GLOW_TYPES.put(original, glow);
        return glow;
    }

    private static @Nullable ResourceLocation texture(RenderType type) {
        if (!(type instanceof CompositeRenderTypeAccessor composite)) return null;
        RenderStateShard.EmptyTextureStateShard texture = ((CompositeStateAccessor) (Object) composite.vector3$state()).vector3$textureState();
        return texture instanceof TextureStateShardAccessor accessor ? accessor.vector3$texture().orElse(null) : null;
    }
}
