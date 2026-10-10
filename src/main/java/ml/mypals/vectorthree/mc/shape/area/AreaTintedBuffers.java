package ml.mypals.vectorthree.mc.shape.area;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ml.mypals.vectorthree.mixin.minecraft.CompositeRenderTypeAccessor;
import ml.mypals.vectorthree.mixin.minecraft.CompositeStateAccessor;
import ml.mypals.vectorthree.mixin.minecraft.TextureStateShardAccessor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A buffer source that draws everything translucent, scaled by an alpha: what an area with a colour alpha below 1
 * does to the block entities and entities it carries. Opaque entity layers (which ignore alpha) become their
 * translucent twins.
 */
public final class AreaTintedBuffers implements MultiBufferSource {
    private static final Map<RenderType, RenderType> VARIANTS = new ConcurrentHashMap<>();

    private final MultiBufferSource delegate;
    private final float alpha;

    public AreaTintedBuffers(MultiBufferSource delegate, float alpha) {
        this.delegate = delegate;
        this.alpha = alpha;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return new Tint(delegate.getBuffer(variant(type)), alpha);
    }

    private static RenderType variant(RenderType original) {
        if (original.sortOnUpload()) return original;
        return VARIANTS.computeIfAbsent(original, key -> {
            ResourceLocation texture = textureOf(key);
            if (texture != null && key.format().equals(DefaultVertexFormat.NEW_ENTITY)) return RenderType.entityTranslucent(texture);
            if (key.format().equals(DefaultVertexFormat.BLOCK)) return RenderType.translucentMovingBlock();
            return key;
        });
    }

    private static @Nullable ResourceLocation textureOf(RenderType type) {
        if (!(type instanceof CompositeRenderTypeAccessor composite)) return null;
        RenderStateShard.EmptyTextureStateShard texture = ((CompositeStateAccessor) (Object) composite.vector3$state()).vector3$textureState();
        return texture instanceof TextureStateShardAccessor accessor ? accessor.vector3$texture().orElse(null) : null;
    }

    private record Tint(VertexConsumer delegate, float alpha) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            delegate.setColor(r, g, b, Math.round(a * alpha));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }
}
