package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.GradingCurves;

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

public final class ColorCurvesEffect {
    private static final int SAMPLES = 64;
    private static RenderPipeline pipeline;
    private static GpuBuffer parameters;

    private ColorCurvesEffect() {}

    public static void render(RenderTarget main, GradingCurves value) {
        if (value.equals(GradingCurves.defaults())) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("color_curves", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withUniform("GradingCurves", UniformType.UNIFORM_BUFFER).build(), GpuFormat.RGBA8_UNORM, null);
            parameters = Gpu.device().createBuffer(() -> "vector3_color_curves",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SAMPLES * 32);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder data = Std140Builder.onStack(stack, SAMPLES * 32);
            for (int base = 0; base < 8; base += 4) {
                for (int i = 0; i < SAMPLES; i++) {
                    float x = i / (float) (SAMPLES - 1);
                    data.putVec4(value.get(base).evaluate(x), value.get(base + 1).evaluate(x),
                            value.get(base + 2).evaluate(x), value.get(base + 3).evaluate(x));
                }
            }
            Gpu.device().createCommandEncoder().writeToBuffer(parameters.slice(), data.get());
        }
        RenderTarget target = ScreenPass.scratch(main);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_color_curves", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.setUniform("GradingCurves", parameters);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }
}
