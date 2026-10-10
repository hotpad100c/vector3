package ml.mypals.vectorthree.mc.gpu;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import java.nio.ByteBuffer;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

public final class GpuBuffer implements AutoCloseable {
    public static final int USAGE_MAP_READ = 1;
    public static final int USAGE_MAP_WRITE = 2;
    public static final int USAGE_HINT_CLIENT_STORAGE = 4;
    public static final int USAGE_COPY_DST = 8;
    public static final int USAGE_COPY_SRC = 16;
    public static final int USAGE_VERTEX = 32;
    public static final int USAGE_INDEX = 64;
    public static final int USAGE_UNIFORM = 128;
    public static final int USAGE_UNIFORM_TEXEL_BUFFER = 256;

    private final String label;
    private final int usage;
    private final long size;
    private int id;
    private Map<GpuFormat, Integer> texelTextures;

    GpuBuffer(Supplier<String> label, int usage, long size, ByteBuffer data) {
        this.label = label.get();
        this.usage = usage;
        this.size = size;
        this.id = GL15.glGenBuffers();
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, id);
        if (data != null) GL15.glBufferData(GL31.GL_COPY_WRITE_BUFFER, data, GL15.GL_DYNAMIC_DRAW);
        else GL15.glBufferData(GL31.GL_COPY_WRITE_BUFFER, size, GL15.GL_DYNAMIC_DRAW);
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
    }

    public int id() {
        return id;
    }

    public long size() {
        return size;
    }

    public int usage() {
        return usage;
    }

    public String label() {
        return label;
    }

    public boolean isClosed() {
        return id == 0;
    }

    public GpuBufferSlice slice() {
        return new GpuBufferSlice(this, 0, size);
    }

    public GpuBufferSlice slice(long offset, long length) {
        return new GpuBufferSlice(this, offset, length);
    }

    /** The buffer texture that reads this buffer as {@code format}, created on first use. */
    int texelTexture(GpuFormat format) {
        if (texelTextures == null) texelTextures = new EnumMap<>(GpuFormat.class);
        return texelTextures.computeIfAbsent(format, f -> {
            int texture = org.lwjgl.opengl.GL11.glGenTextures();
            org.lwjgl.opengl.GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, texture);
            GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, f.internal, id);
            org.lwjgl.opengl.GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, 0);
            return texture;
        });
    }

    @Override
    public void close() {
        if (id == 0) return;
        if (texelTextures != null) for (int texture : texelTextures.values()) org.lwjgl.opengl.GL11.glDeleteTextures(texture);
        texelTextures = null;
        GL15.glDeleteBuffers(id);
        id = 0;
    }
}
