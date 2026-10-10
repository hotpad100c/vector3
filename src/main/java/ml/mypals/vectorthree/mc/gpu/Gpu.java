package ml.mypals.vectorthree.mc.gpu;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.jetbrains.annotations.Nullable;

/** Entry points of the thin GPU layer that stands in for 26.x GpuDevice on 1.21.1 plain GL. */
public final class Gpu {
    private static GpuDevice device;

    private Gpu() {}

    public static GpuDevice device() {
        if (device == null) device = new GpuDevice();
        return device;
    }

    public static GpuTextureView color(RenderTarget target) {
        return new GpuTextureView(target.getColorTextureId(), target.width, target.height, target.frameBufferId);
    }

    public static @Nullable GpuTextureView depth(RenderTarget target) {
        return target.useDepth ? new GpuTextureView(target.getDepthTextureId(), target.width, target.height, target.frameBufferId) : null;
    }

    public static RenderTarget target(String name, int width, int height, boolean useDepth, GpuFormat format) {
        return new FormatTarget(name, width, height, useDepth, format);
    }

    public static MipTexture mipTexture(int width, int height, int levels, GpuFormat format) {
        return new MipTexture(width, height, levels, format);
    }

    public static GpuSampler linear() {
        return GpuSampler.clamp(FilterMode.LINEAR);
    }

    public static GpuSampler nearest() {
        return GpuSampler.clamp(FilterMode.NEAREST);
    }
}
