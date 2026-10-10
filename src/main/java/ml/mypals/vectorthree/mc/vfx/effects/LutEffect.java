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

public final class LutEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer settings;

    private LutEffect() {}

    public static void render(RenderTarget main, ScreenVFX value) {
        if (value.lutStrength() <= 0.001f) return;
        var lutView = EffectTextures.view(value.lut());
        if (lutView == null) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("lut", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withSampler("LutSampler")
                    .withUniform("LutSettings", UniformType.UNIFORM_BUFFER).build(), GpuFormat.RGBA8_UNORM, null);
            settings = Gpu.device().createBuffer(() -> "vector3_lut_settings",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 16).putVec4(value.lutStrength(), 0, 0, 0).get();
            Gpu.device().createCommandEncoder().writeToBuffer(settings.slice(), data);
        }
        RenderTarget target = ScreenPass.scratch(main);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_lut", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.bindTexture("LutSampler", lutView, ScreenPass.linear());
            pass.setUniform("LutSettings", settings);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }
}
