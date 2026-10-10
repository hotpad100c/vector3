package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.mc.gpu.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.BlendFunction;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.gpu.UniformType;
import ml.mypals.vectorthree.core.fade.ScreenVFX;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

public final class FadeEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer colour;

    private FadeEffect() {}

    public static void render(RenderTarget main, ScreenVFX value) {
        if (value.opacity() <= 0.001f) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("fade", BindGroupLayout.builder()
                    .withUniform("FadeColor", UniformType.UNIFORM_BUFFER).build(),
                    GpuFormat.RGBA8_UNORM, BlendFunction.TRANSLUCENT);
            colour = Gpu.device().createBuffer(() -> "vector3_fade_colour",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 16).putVec4(value.red(), value.green(),
                    value.blue(), Math.clamp(value.opacity(), 0, 1)).get();
            Gpu.device().createCommandEncoder().writeToBuffer(colour.slice(), data);
        }
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_fade", Gpu.color(main), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("FadeColor", colour);
            pass.draw(3, 1, 0, 0);
        }
    }
}
