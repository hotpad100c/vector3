package ml.mypals.vectorthree.mc.shape.area;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.BlendFunction;
import ml.mypals.vectorthree.mc.gpu.ColorTargetState;
import ml.mypals.vectorthree.mc.gpu.DepthStencilState;
import ml.mypals.vectorthree.mc.gpu.FilterMode;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.GpuSampler;
import ml.mypals.vectorthree.mc.gpu.GpuTextureView;
import ml.mypals.vectorthree.mc.gpu.PrimitiveTopology;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.gpu.UniformType;
import ml.mypals.vectorthree.mc.render.DrawType;
import ml.mypals.vectorthree.mixin.minecraft.LightTextureAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.joml.Matrix4fc;

import java.util.Optional;

/** The pipelines area and blast meshes are drawn with: vanilla's block shading with the fog taken at the destination. */
final class AreaRenderType {
    enum Layer { SOLID, CUTOUT, TRANSLUCENT }

    private static final RenderPipeline[] PLAIN = new RenderPipeline[3], SKINNED = new RenderPipeline[3];

    private AreaRenderType() {}

    static RenderPipeline plain(Layer layer) {
        return pipeline(layer, false);
    }

    /** BlastShape's GPU-skinned block layers, with core/blast_skin. */
    static RenderPipeline skinned(Layer layer) {
        return pipeline(layer, true);
    }

    private static RenderPipeline pipeline(Layer layer, boolean skinned) {
        RenderPipeline[] cache = skinned ? SKINNED : PLAIN;
        if (cache[layer.ordinal()] == null) {
            String name = (skinned ? "blast_skin_" : "area_") + layer.name().toLowerCase(java.util.Locale.ROOT);
            BindGroupLayout.Builder layout = BindGroupLayout.builder().withSampler("Sampler0").withSampler("Sampler2");
            if (skinned) {
                layout.withUniform("BlastBlockOf", UniformType.TEXEL_BUFFER, GpuFormat.R32_SINT)
                        .withUniform("BlastTransforms", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_FLOAT);
            }
            RenderPipeline.Builder builder = RenderPipeline.builder()
                    .withLocation(Mod.id("pipeline/" + name))
                    .withVertexShader(skinned ? "core/blast_skin" : "core/area_block")
                    .withFragmentShader("core/area_block")
                    .withBindGroupLayout(layout.build())
                    .withVertexFormat(DefaultVertexFormat.BLOCK)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withDepthStencilState(DepthStencilState.DEFAULT)
                    .withCull(true);
            if (layer == Layer.CUTOUT) builder.withShaderDefine("CUTOUT");
            builder.withColorTargetState(layer == Layer.TRANSLUCENT
                    ? new ColorTargetState(BlendFunction.TRANSLUCENT)
                    : new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL));
            cache[layer.ordinal()] = RenderPipeline.register(builder.build());
        }
        return cache[layer.ordinal()];
    }

    /**
     * Sets a pass up for one mesh: the matrices, the colour, the fog (measured from {@code fogModel}, which takes the
     * mesh to where the camera sees it), the block atlas and the lightmap.
     */
    static void begin(RenderPass pass, RenderPipeline pipeline, Matrix4fc modelView, Matrix4fc fogModel, float[] color) {
        pass.setPipeline(pipeline);
        pass.setUniform("ModelViewMat", modelView);
        pass.setUniform("ProjMat", RenderSystem.getProjectionMatrix());
        pass.setUniform("TextureMat", fogModel);
        pass.setUniform("ModelOffset", 0f, 0f, 0f);
        pass.setUniform("ColorModulator", color[0], color[1], color[2], color[3]);
        pass.setUniform("FogStart", RenderSystem.getShaderFogStart());
        pass.setUniform("FogEnd", RenderSystem.getShaderFogEnd());
        float[] fog = RenderSystem.getShaderFogColor();
        pass.setUniform("FogColor", fog[0], fog[1], fog[2], fog[3]);
        pass.setUniform("FogShape", RenderSystem.getShaderFogShape().getIndex());
        pass.bindTexture("Sampler0", DrawType.view(TextureAtlas.LOCATION_BLOCKS), GpuSampler.clamp(FilterMode.NEAREST));
        pass.bindTexture("Sampler2", new GpuTextureView(((LightTextureAccessor) Minecraft.getInstance().gameRenderer.lightTexture()).vector3$texture().getId(), 16, 16),
                GpuSampler.clamp(FilterMode.LINEAR));
    }
}
