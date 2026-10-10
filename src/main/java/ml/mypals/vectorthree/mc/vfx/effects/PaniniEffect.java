package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.PaniniSettings;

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

public final class PaniniEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer settings;
    private PaniniEffect() {}

    public static void render(RenderTarget main, PaniniSettings value) {
        if (value.distance() <= 0.001f) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("panini", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withUniform("PaniniSettings", UniformType.UNIFORM_BUFFER).build(), GpuFormat.RGBA8_UNORM, null);
            settings = Gpu.device().createBuffer(() -> "vector3_panini",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 16).putVec4(value.distance(), value.crop(),
                    (float) main.width / main.height, 0).get();
            Gpu.device().createCommandEncoder().writeToBuffer(settings.slice(), data);
        }
        RenderTarget target = ScreenPass.scratch(main);
        assert Gpu.color(target) != null;
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_panini", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.setUniform("PaniniSettings", settings);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }
}
