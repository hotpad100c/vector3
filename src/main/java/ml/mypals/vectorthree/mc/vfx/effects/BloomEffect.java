package ml.mypals.vectorthree.mc.vfx.effects;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.fade.effects.BloomSettings;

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
import ml.mypals.vectorthree.core.fade.effects.ColorGradingSettings.Rgb;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

/** Five-level HDR blur pyramid, composited onto the LDR scene. */
public final class BloomEffect {
    private static final int LEVELS = 5;
    private static final GpuFormat FORMAT = GpuFormat.RGBA16_FLOAT;
    private static final RenderTarget[] down = new RenderTarget[LEVELS], up = new RenderTarget[LEVELS];
    private static final GpuBuffer[] steps = new GpuBuffer[LEVELS * 2];
    private static RenderPipeline prefilterPipeline, downPipeline, upPipeline, compositePipeline;
    private static GpuBuffer prefilterSettings, compositeSettings;

    private BloomEffect() {}

    public static void render(RenderTarget main, BloomSettings value) {
        if (value.intensity() <= 0.001f) return;
        ensure(main);
        write(prefilterSettings, value.threshold(), value.softKnee(), value.clamp(), value.antiFlicker() ? 1 : 0,
                1f / main.width, 1f / main.height, value.highQuality() ? 1 : 0, 0);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_bloom_prefilter", Gpu.color(down[0]), Optional.empty())) {
            pass.setPipeline(prefilterPipeline);
            pass.bindTexture("InSampler", Gpu.color(main), ScreenPass.linear());
            pass.setUniform("BloomPrefilter", prefilterSettings);
            pass.draw(3, 1, 0, 0);
        }
        for (int level = 1; level < LEVELS; level++) {
            RenderTarget source = down[level - 1];
            write(steps[level], 1f / source.width, 1f / source.height, value.highQuality() ? 1 : 0, 0);
            try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                    () -> "vector3_bloom_down", Gpu.color(down[level]), Optional.empty())) {
                pass.setPipeline(downPipeline);
                pass.bindTexture("InSampler", Gpu.color(source), ScreenPass.linear());
                pass.setUniform("BloomStep", steps[level]);
                pass.draw(3, 1, 0, 0);
            }
        }
        RenderTarget wide = down[LEVELS - 1];
        for (int level = LEVELS - 2; level >= 0; level--) {
            float scatter = Math.clamp(value.radius() * 1.2f, 0.01f, 1f);
            write(steps[LEVELS + level], 1f / wide.width, 1f / wide.height, scatter, 0);
            try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                    () -> "vector3_bloom_up", Gpu.color(up[level]), Optional.empty())) {
                pass.setPipeline(upPipeline);
                pass.bindTexture("PrevSampler", Gpu.color(wide), ScreenPass.linear());
                pass.bindTexture("CurrentSampler", Gpu.color(down[level]), ScreenPass.linear());
                pass.setUniform("BloomStep", steps[LEVELS + level]);
                pass.draw(3, 1, 0, 0);
            }
            wide = up[level];
        }
        var dirtView = value.dirtIntensity() > 0 ? EffectTextures.view(value.dirtTexture()) : null;
        boolean hasDirt = dirtView != null;
        if (!hasDirt) dirtView = Gpu.color(wide);
        Rgb tint = value.tint();
        write(compositeSettings, tint.r() * value.intensity(), tint.g() * value.intensity(),
                tint.b() * value.intensity(), hasDirt ? value.dirtIntensity() : 0);
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                () -> "vector3_bloom_composite", Gpu.color(main), Optional.empty())) {
            pass.setPipeline(compositePipeline);
            pass.bindTexture("InSampler", Gpu.color(wide), ScreenPass.linear());
            pass.bindTexture("DirtSampler", dirtView, ScreenPass.linear());
            pass.setUniform("BloomComposite", compositeSettings);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void write(GpuBuffer buffer, float x, float y, float z, float w) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 16).putVec4(x, y, z, w).get();
            Gpu.device().createCommandEncoder().writeToBuffer(buffer.slice(), data);
        }
    }

    private static void write(GpuBuffer buffer, float a, float b, float c, float d,
                              float e, float f, float g, float h) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, 32).putVec4(a, b, c, d).putVec4(e, f, g, h).get();
            Gpu.device().createCommandEncoder().writeToBuffer(buffer.slice(), data);
        }
    }

    private static void ensure(RenderTarget main) {
        if (prefilterPipeline == null) {
            prefilterPipeline = ScreenPass.pipeline("bloom_prefilter", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withUniform("BloomPrefilter", UniformType.UNIFORM_BUFFER).build(), FORMAT, null);
            downPipeline = ScreenPass.pipeline("bloom_down", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withUniform("BloomStep", UniformType.UNIFORM_BUFFER).build(), FORMAT, null);
            upPipeline = ScreenPass.pipeline("bloom_up", BindGroupLayout.builder()
                    .withSampler("PrevSampler")
                    .withSampler("CurrentSampler")
                    .withUniform("BloomStep", UniformType.UNIFORM_BUFFER).build(), FORMAT, null);
            compositePipeline = ScreenPass.pipeline("bloom_composite", BindGroupLayout.builder()
                    .withSampler("InSampler")
                    .withSampler("DirtSampler")
                    .withUniform("BloomComposite", UniformType.UNIFORM_BUFFER).build(),
                    GpuFormat.RGBA8_UNORM, BlendFunction.ADDITIVE);
            prefilterSettings = buffer("prefilter", 32);
            compositeSettings = buffer("composite", 16);
            for (int i = 0; i < steps.length; i++) steps[i] = buffer("step_" + i, 16);
        }
        for (int i = 0; i < LEVELS; i++) {
            int w = Math.max(1, main.width >> (i + 1)), h = Math.max(1, main.height >> (i + 1));
            if (down[i] == null) {
                down[i] = Gpu.target("vector3_bloom_down_" + i, w, h, false, FORMAT);
                up[i] = Gpu.target("vector3_bloom_up_" + i, w, h, false, FORMAT);
            } else if (down[i].width != w || down[i].height != h) {
                down[i].resize(w, h, false);
                up[i].resize(w, h, false);
            }
        }
    }

    private static GpuBuffer buffer(String name, int size) {
        return Gpu.device().createBuffer(() -> "vector3_bloom_" + name,
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, size);
    }
}
