package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.ColorGradingSettings;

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

import java.nio.ByteBuffer;
import java.util.Optional;

import static ml.mypals.vectorthree.core.fade.effects.ColorGradingSettings.Rgb;

public final class ColorGradingEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer parameters;

    private ColorGradingEffect() {}

    public static void render(RenderTarget main, ColorGradingSettings value) {
        ensurePipeline();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder builder = Std140Builder.onStack(stack, 128)
                    .putVec4(value.exposure(), value.temperature(), value.tint(), value.hue())
                    .putVec4(value.saturation(), value.contrast(), value.toneMap(), 0);
            putRgb(builder, value.mixerRed());
            putRgb(builder, value.mixerGreen());
            putRgb(builder, value.mixerBlue());
            putRgb(builder, value.lift());
            putRgb(builder, value.gamma());
            putRgb(builder, value.gain());
            ByteBuffer data = builder.get();
            Gpu.device().createCommandEncoder().writeToBuffer(parameters.slice(), data);
        }
        RenderTarget target = ScreenPass.scratch(main);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_color_grading", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.setUniform("ColorGradingSettings", parameters);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
        ColorCurvesEffect.render(main, value.curves());
        AdvancedGradingEffect.render(main, value.advanced());
    }

    private static void putRgb(Std140Builder builder, Rgb value) {
        builder.putVec4(value.r(), value.g(), value.b(), 0);
    }

    private static void ensurePipeline() {
        if (pipeline != null) return;
        pipeline = ScreenPass.pipeline("color_grading", BindGroupLayout.builder()
                .withSampler("InSampler")
                .withUniform("ColorGradingSettings", UniformType.UNIFORM_BUFFER).build(),
                GpuFormat.RGBA8_UNORM, null);
        parameters = Gpu.device().createBuffer(() -> "vector3_color_grading_settings",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 128);
    }
}
