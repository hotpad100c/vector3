package ml.mypals.vectorthree.mc.gpu;

/**
 * A GL texture and, when it is a render target attachment, that target framebuffer. {@code levels} above 0 marks a
 * mip chain: {@code level} then picks the one level the view samples, or -1 for the whole chain.
 */
public record GpuTextureView(int id, int width, int height, int framebuffer, int level, int levels) {
    public GpuTextureView(int id, int width, int height, int framebuffer) {
        this(id, width, height, framebuffer, -1, 0);
    }

    public GpuTextureView(int id, int width, int height) {
        this(id, width, height, -1, -1, 0);
    }
}
