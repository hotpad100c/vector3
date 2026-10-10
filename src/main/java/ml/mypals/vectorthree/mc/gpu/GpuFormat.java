package ml.mypals.vectorthree.mc.gpu;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public enum GpuFormat {
    RGBA8_UNORM(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE),
    RGBA16_FLOAT(GL30.GL_RGBA16F, GL11.GL_RGBA, GL11.GL_FLOAT),
    RGBA32_FLOAT(GL30.GL_RGBA32F, GL11.GL_RGBA, GL11.GL_FLOAT),
    R16_FLOAT(GL30.GL_R16F, GL11.GL_RED, GL11.GL_FLOAT),
    R32_FLOAT(GL30.GL_R32F, GL11.GL_RED, GL11.GL_FLOAT),
    R8_UNORM(GL30.GL_R8, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE),
    R32_UINT(GL30.GL_R32UI, GL30.GL_RED_INTEGER, GL11.GL_UNSIGNED_INT),
    R32_SINT(GL30.GL_R32I, GL30.GL_RED_INTEGER, GL11.GL_INT);

    public final int internal, format, type;

    GpuFormat(int internal, int format, int type) {
        this.internal = internal;
        this.format = format;
        this.type = type;
    }
}
