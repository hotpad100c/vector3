package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.OcclusionSettings;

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

public final class OcclusionEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer settings;
    private OcclusionEffect() {}

    public static void render(RenderTarget main, OcclusionSettings value) {
        if (!DepthOfFieldEffect.hasCapturedDepth() || value.intensity() <= 0.001f) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("occlusion", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withSampler("DistanceSampler")
                    .withUniform("OcclusionSettings", UniformType.UNIFORM_BUFFER).build(), GpuFormat.RGBA8_UNORM, null);
            settings = Gpu.device().createBuffer(() -> "vector3_occlusion",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 32);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 32)
                    .putVec4(value.intensity(), value.radius(), value.bias(), value.samples())
                    .putVec4(1f / main.width, 1f / main.height, DepthOfFieldEffect.projectionY(), 0).get();
            Gpu.device().createCommandEncoder().writeToBuffer(settings.slice(), data);
        }
        RenderTarget target = ScreenPass.scratch(main);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_occlusion", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.bindTexture("DistanceSampler", DepthOfFieldEffect.distanceView(), ScreenPass.nearest());
            pass.setUniform("OcclusionSettings", settings);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }
}
