package ml.mypals.vectorthree.mc.gpu;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** A framebuffer whose color attachment has a chosen format; vanilla's RenderTarget is always RGBA8. */
public final class FormatTarget extends RenderTarget {
    private final String name;
    private final GpuFormat format;

    public FormatTarget(String name, int width, int height, boolean useDepth, GpuFormat format) {
        super(useDepth);
        this.name = name;
        this.format = format;
        RenderSystem.assertOnRenderThreadOrInit();
        resize(width, height, false);
    }

    public String name() {
        return name;
    }

    public GpuFormat format() {
        return format;
    }

    public void resize(int width, int height) {
        resize(width, height, false);
    }

    @Override
    public void createBuffers(int width, int height, boolean clearError) {
        RenderSystem.assertOnRenderThreadOrInit();
        int max = RenderSystem.maxSupportedTextureSize();
        if (width <= 0 || width > max || height <= 0 || height > max)
            throw new IllegalArgumentException("Target " + width + "x" + height + " size out of bounds (max. size: " + max + ")");
        viewWidth = width;
        viewHeight = height;
        this.width = width;
        this.height = height;
        frameBufferId = GlStateManager.glGenFramebuffers();
        colorTextureId = TextureUtil.generateTextureId();
        if (useDepth) {
            depthBufferId = TextureUtil.generateTextureId();
            GlStateManager._bindTexture(depthBufferId);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, width, height, 0,
                    GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, null);
        }
        GlStateManager._bindTexture(colorTextureId);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        filterMode = GL11.GL_NEAREST;
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, format.internal, width, height, 0, format.format, format.type, null);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, frameBufferId);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTextureId, 0);
        if (useDepth)
            GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthBufferId, 0);
        checkStatus();
        clear(clearError);
        unbindRead();
    }
}
