package ml.mypals.vectorthree.mc.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/** One texture with a chain of mip levels, each of which can be drawn into and sampled on its own. */
public final class MipTexture implements AutoCloseable {
    private final int id;
    private final int width, height, levels;
    private final int[] framebuffers;

    public MipTexture(int width, int height, int levels, GpuFormat format) {
        this.width = width;
        this.height = height;
        this.levels = levels;
        this.id = TextureUtil.generateTextureId();
        GlStateManager._bindTexture(id);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, levels - 1);
        for (int level = 0; level < levels; level++) {
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, level, format.internal, Math.max(1, width >> level),
                    Math.max(1, height >> level), 0, format.format, format.type, null);
        }
        int previous = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        framebuffers = new int[levels];
        for (int level = 0; level < levels; level++) {
            framebuffers[level] = GlStateManager.glGenFramebuffers();
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffers[level]);
            GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, id, level);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous);
    }

    public int getWidth(int level) {
        return Math.max(1, width >> level);
    }

    public int getHeight(int level) {
        return Math.max(1, height >> level);
    }

    public int levels() {
        return levels;
    }

    /** The whole chain, to sample with a level of detail. */
    public GpuTextureView view() {
        return new GpuTextureView(id, width, height, -1, -1, levels);
    }

    /** One level, to draw into or to sample alone. */
    public GpuTextureView view(int level) {
        return new GpuTextureView(id, getWidth(level), getHeight(level), framebuffers[level], level, levels);
    }

    @Override
    public void close() {
        for (int framebuffer : framebuffers) GlStateManager._glDeleteFramebuffers(framebuffer);
        TextureUtil.releaseTextureId(id);
    }
}
