package ml.mypals.vectorthree.mc.text;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.BlendFunction;
import ml.mypals.vectorthree.mc.gpu.ColorTargetState;
import ml.mypals.vectorthree.mc.gpu.CompareOp;
import ml.mypals.vectorthree.mc.gpu.DepthStencilState;
import ml.mypals.vectorthree.mc.gpu.FilterMode;
import ml.mypals.vectorthree.mc.gpu.GpuSampler;
import ml.mypals.vectorthree.mc.gpu.PrimitiveTopology;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.render.DrawType;
import ml.mypals.vectorthree.mc.render.TextGlow;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Draw types for SDF text. The PARTICLE vertex format carries the per-glyph style in its UV2 slot. Sampled with
 * linear filtering, which the distance field needs to reconstruct smooth edges.
 */
final class SdfTextRenderTypes {
    private static RenderPipeline normalPipeline;
    private static RenderPipeline seeThroughPipeline;
    private static RenderPipeline glowPipeline;
    private static RenderPipeline glowSeeThroughPipeline;
    private static final Map<ResourceLocation, DrawType> NORMAL = new HashMap<>();
    private static final Map<ResourceLocation, DrawType> SEE_THROUGH = new HashMap<>();
    private static final Map<ResourceLocation, DrawType> GLOW = new HashMap<>();
    private static final Map<ResourceLocation, DrawType> GLOW_SEE_THROUGH = new HashMap<>();

    private SdfTextRenderTypes() {}

    static DrawType get(ResourceLocation atlasPage, boolean seeThrough) {
        if (normalPipeline == null) {
            normalPipeline = register("sdf_text", new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true));
            seeThroughPipeline = register("sdf_text_see_through", new DepthStencilState(CompareOp.ALWAYS_PASS, true));
        }
        Map<ResourceLocation, DrawType> cache = seeThrough ? SEE_THROUGH : NORMAL;
        return cache.computeIfAbsent(atlasPage, page -> DrawType.textured(
                seeThrough ? "vector3_sdf_text_see_through" : "vector3_sdf_text",
                seeThrough ? seeThroughPipeline : normalPipeline, "Sampler0", page, GpuSampler.clamp(FilterMode.LINEAR)));
    }

    // Drawn into TextGlow's HDR buffer: tested against the copied scene depth but never writing it.
    static DrawType getGlow(ResourceLocation atlasPage, boolean seeThrough) {
        if (glowPipeline == null) {
            glowPipeline = registerGlow("sdf_text_glow", CompareOp.LESS_THAN_OR_EQUAL);
            glowSeeThroughPipeline = registerGlow("sdf_text_glow_see_through", CompareOp.ALWAYS_PASS);
        }
        Map<ResourceLocation, DrawType> cache = seeThrough ? GLOW_SEE_THROUGH : GLOW;
        return cache.computeIfAbsent(atlasPage, page -> DrawType.textured(
                seeThrough ? "vector3_sdf_text_glow_see_through" : "vector3_sdf_text_glow",
                seeThrough ? glowSeeThroughPipeline : glowPipeline, "Sampler0", page, GpuSampler.clamp(FilterMode.LINEAR)));
    }

    private static RenderPipeline registerGlow(String name, CompareOp depthTest) {
        return RenderPipeline.register(RenderPipeline.builder()
                .withLocation(Mod.id(name))
                .withVertexShader("core/sdf_text")
                .withFragmentShader("core/sdf_text_glow")
                .withBindGroupLayout(BindGroupLayout.builder().withSampler("Sampler0").build())
                .withVertexFormat(DefaultVertexFormat.PARTICLE)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), TextGlow.FORMAT,
                        ColorTargetState.WRITE_ALL))
                .withDepthStencilState(new DepthStencilState(depthTest, false))
                .withCull(false)
                .build());
    }

    private static RenderPipeline register(String name, DepthStencilState depth) {
        return RenderPipeline.register(RenderPipeline.builder()
                .withLocation(Mod.id(name))
                .withVertexShader("core/sdf_text")
                .withFragmentShader("core/sdf_text")
                .withBindGroupLayout(BindGroupLayout.builder().withSampler("Sampler0").build())
                .withVertexFormat(DefaultVertexFormat.PARTICLE)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(depth)
                .withCull(false)
                .build());
    }
}
