package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.FlareSettings;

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

public final class FlareEffect {
    private static RenderPipeline pipeline;
    private static GpuBuffer settings;
    private FlareEffect() {}

    public static void render(RenderTarget main, FlareSettings value) {
        if (value.intensity() <= 0.001f) return;
        SunScreen.Light light = SunScreen.locate();
        if (light == null || light.x() < 0 || light.x() > 1 || light.y() < 0 || light.y() > 1) return;
        if (pipeline == null) {
            pipeline = ScreenPass.pipeline("flare", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withSampler("DistanceSampler")
                    .withUniform("FlareSettings", UniformType.UNIFORM_BUFFER).build(), GpuFormat.RGBA8_UNORM, null);
            settings = Gpu.device().createBuffer(() -> "vector3_flare_settings",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 48);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 48)
                    .putVec4(value.intensity(), value.threshold(), value.ghosts(), value.halo())
                    .putVec4(value.chromatic(), 1f / main.width, 1f / main.height,
                            (float) main.width / main.height)
                    .putVec4(light.x(), light.y(), light.fade(), light.kind() == SunScreen.Kind.MOON ? 1 : 0).get();
            Gpu.device().createCommandEncoder().writeToBuffer(settings.slice(), data);
        }
        RenderTarget target = ScreenPass.scratch(main);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_flare", Gpu.color(target), Optional.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.bindTexture("DistanceSampler", DepthOfFieldEffect.distanceView(), ScreenPass.nearest());
            pass.setUniform("FlareSettings", settings);
            pass.draw(3, 1, 0, 0);
        }
        ScreenPass.copy(target, main);
    }
}
