package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.AdvancedGradingSettings;

import ml.mypals.vectorthree.mc.gpu.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.gpu.UniformType;
import ml.mypals.vectorthree.core.fade.effects.ColorGradingSettings.Rgb;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

public final class AdvancedGradingEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer parameters;
    private AdvancedGradingEffect() {}

    public static void render(RenderTarget main, AdvancedGradingSettings value) {
        if (value.equals(AdvancedGradingSettings.defaults())) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("advanced_grading", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withUniform("AdvancedGradingSettings", UniformType.UNIFORM_BUFFER).build(),
                    GpuFormat.RGBA8_UNORM, null);
            parameters = Gpu.device().createBuffer(() -> "vector3_advanced_grading",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 96);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder data = Std140Builder.onStack(stack, 96);
            put(data, value.splitShadows()); put(data, value.splitHighlights());
            put(data, value.shadows()); put(data, value.midtones()); put(data, value.highlights());
            data.putVec4(value.splitBalance(), value.shadowEnd(), value.highlightStart(), 0);
            Gpu.device().createCommandEncoder().writeToBuffer(parameters.slice(), data.get());
        }
        RenderTarget target = ScreenPass.scratch(main);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_advanced_grading", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.setUniform("AdvancedGradingSettings", parameters);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }

    private static void put(Std140Builder data, Rgb rgb) { data.putVec4(rgb.r(), rgb.g(), rgb.b(), 0); }
}
