package ml.mypals.vectorthree.mc.gpu;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL33;

import java.util.EnumMap;
import java.util.Map;

public final class GpuSampler {
    private static final Map<FilterMode, GpuSampler> CLAMP = new EnumMap<>(FilterMode.class);
    private static final Map<FilterMode, GpuSampler> REPEAT = new EnumMap<>(FilterMode.class);

    private static final Map<FilterMode, GpuSampler> MIPPED = new EnumMap<>(FilterMode.class);

    private final FilterMode filter;
    private final int wrap;
    private final boolean mipmapped;
    private int id;

    private GpuSampler(FilterMode filter, int wrap, boolean mipmapped) {
        this.filter = filter;
        this.wrap = wrap;
        this.mipmapped = mipmapped;
    }

    public static GpuSampler clamp(FilterMode filter) {
        return CLAMP.computeIfAbsent(filter, f -> new GpuSampler(f, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE, false));
    }

    public static GpuSampler clampMipmapped(FilterMode filter) {
        return MIPPED.computeIfAbsent(filter, f -> new GpuSampler(f, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE, true));
    }

    public static GpuSampler repeat(FilterMode filter) {
        return REPEAT.computeIfAbsent(filter, f -> new GpuSampler(f, GL11.GL_REPEAT, false));
    }

    public int id() {
        if (id == 0) {
            id = GL33.glGenSamplers();
            int mode = filter == FilterMode.LINEAR ? GL11.GL_LINEAR : GL11.GL_NEAREST;
            GL33.glSamplerParameteri(id, GL11.GL_TEXTURE_MIN_FILTER,
                    mipmapped ? (filter == FilterMode.LINEAR ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_NEAREST_MIPMAP_NEAREST) : mode);
            GL33.glSamplerParameteri(id, GL11.GL_TEXTURE_MAG_FILTER, mode);
            GL33.glSamplerParameteri(id, GL11.GL_TEXTURE_WRAP_S, wrap);
            GL33.glSamplerParameteri(id, GL11.GL_TEXTURE_WRAP_T, wrap);
        }
        return id;
    }
}
