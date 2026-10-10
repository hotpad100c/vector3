package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.LensSettings;

import ml.mypals.vectorthree.mc.gpu.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.gpu.UniformType;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

public final class LensEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer parameters;
    private LensEffect() {}

    public static void render(RenderTarget main, LensSettings value) {
        if (Math.abs(value.distortion()) < 0.001f && value.chromatic() < 0.001f) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("lens", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withUniform("LensSettings", UniformType.UNIFORM_BUFFER).build(), GpuFormat.RGBA8_UNORM, null);
            parameters = Gpu.device().createBuffer(() -> "vector3_lens_settings",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 16).putVec4(value.distortion(), value.chromatic(),
                    value.centerX(), value.centerY()).get();
            Gpu.device().createCommandEncoder().writeToBuffer(parameters.slice(), data);
        }
        RenderTarget target = ScreenPass.scratch(main);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_lens", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.setUniform("LensSettings", parameters);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }
}
