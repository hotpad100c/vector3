package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.mc.gpu.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.gpu.UniformType;
import ml.mypals.vectorthree.core.fade.ScreenVFX;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

public final class VignetteEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer settings;

    private VignetteEffect() {}

    public static void render(RenderTarget main, ScreenVFX value) {
        if (value.vignette() <= 0.001f) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("vignette", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withUniform("VignetteSettings", UniformType.UNIFORM_BUFFER).build(), GpuFormat.RGBA8_UNORM, null);
            settings = Gpu.device().createBuffer(() -> "vector3_vignette_settings",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 16).putVec4(value.vignette(), value.vignetteRadius(),
                    (float) main.width / main.height, 0).get();
            Gpu.device().createCommandEncoder().writeToBuffer(settings.slice(), data);
        }
        RenderTarget target = ScreenPass.scratch(main);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_vignette", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.setUniform("VignetteSettings", settings);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }
}
