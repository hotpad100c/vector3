package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.GrainSettings;

import ml.mypals.vectorthree.mc.gpu.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.gpu.UniformType;
import net.minecraft.client.Minecraft;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

public final class GrainEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer parameters;
    private GrainEffect() {}

    public static void render(RenderTarget main, GrainSettings value) {
        if (value.intensity() <= 0.001f) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("grain", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withUniform("GrainSettings", UniformType.UNIFORM_BUFFER).build(), GpuFormat.RGBA8_UNORM, null);
            parameters = Gpu.device().createBuffer(() -> "vector3_grain_settings",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 32);
        }
        float time = Minecraft.getInstance().level == null ? 0
                : Minecraft.getInstance().level.getGameTime() * value.speed();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 32)
                    .putVec4(value.intensity(), value.size(), time, value.colored() ? 1 : 0)
                    .putVec4(main.width, main.height, 0, 0).get();
            Gpu.device().createCommandEncoder().writeToBuffer(parameters.slice(), data);
        }
        RenderTarget target = ScreenPass.scratch(main);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_grain", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.setUniform("GrainSettings", parameters);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }
}
