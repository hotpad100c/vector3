package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.Mod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.BlendFunction;
import ml.mypals.vectorthree.mc.gpu.ColorTargetState;
import ml.mypals.vectorthree.mc.gpu.PrimitiveTopology;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.gpu.UniformType;
import ml.mypals.vectorthree.mc.gpu.FilterMode;
import ml.mypals.vectorthree.mc.gpu.GpuSampler;

import java.util.Optional;

public final class ScreenPass {
    private static RenderTarget scratch;
    private static RenderPipeline copyPipeline;

    private ScreenPass() {}

    public static RenderTarget scratch(RenderTarget main) {
        if (scratch == null) scratch = Gpu.target("vector3_vfx_scratch", main.width, main.height,
                false, GpuFormat.RGBA8_UNORM);
        else if (scratch.width != main.width || scratch.height != main.height) scratch.resize(main.width, main.height, false);
        return scratch;
    }

    public static void copy(RenderTarget source, RenderTarget target) {
        if (copyPipeline == null) copyPipeline = pipeline("screen_vfx_copy", BindGroupLayout.builder()
                .withSampler("InSampler").build(),
                GpuFormat.RGBA8_UNORM, null);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_vfx_copy", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(copyPipeline);
            pass.bindTexture("InSampler", Gpu.color(source), linear());
            pass.draw(3, 1, 0, 0);
        }
    }

    public static RenderPipeline pipeline(String name, BindGroupLayout layout, GpuFormat format,
                                          BlendFunction blend) {
        return RenderPipeline.register(RenderPipeline.builder()
                .withLocation(Mod.id("pipeline/" + name))
                .withVertexShader("core/screenquad")
                .withFragmentShader(Mod.id("post/" + name))
                .withBindGroupLayout(layout)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withColorTargetState(new ColorTargetState(Optional.ofNullable(blend), format,
                        ColorTargetState.WRITE_COLOR))
                .withDepthStencilState(Optional.empty()).build());
    }

    public static GpuSampler linear() {
        return GpuSampler.clamp(FilterMode.LINEAR);
    }

    public static GpuSampler nearest() {
        return GpuSampler.clamp(FilterMode.NEAREST);
    }
}
