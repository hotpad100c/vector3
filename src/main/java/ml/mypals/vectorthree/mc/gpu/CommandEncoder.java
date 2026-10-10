package ml.mypals.vectorthree.mc.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Supplier;

public final class CommandEncoder {
    CommandEncoder() {}

    public RenderPass createRenderPass(Supplier<String> label, GpuTextureView color, Optional<Integer> clearColor) {
        return new RenderPass(label, color, clearColor.map(OptionalInt::of).orElseGet(OptionalInt::empty), null,
                OptionalDouble.empty());
    }

    public RenderPass createRenderPass(Supplier<String> label, GpuTextureView color, Optional<Integer> clearColor,
                                       @Nullable GpuTextureView depth, OptionalDouble clearDepth) {
        return new RenderPass(label, color, clearColor.map(OptionalInt::of).orElseGet(OptionalInt::empty), depth,
                clearDepth);
    }

    public void writeToBuffer(GpuBufferSlice slice, ByteBuffer data) {
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, slice.buffer().id());
        GL15.glBufferSubData(GL31.GL_COPY_WRITE_BUFFER, slice.offset(), data);
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
    }

    public void clearColorTexture(GpuTextureView view, Vector4f color) {
        withFramebuffer(view, () -> {
            GlStateManager._clearColor(color.x, color.y, color.z, color.w);
            GlStateManager._colorMask(true, true, true, true);
            GlStateManager._clear(GL11.GL_COLOR_BUFFER_BIT, false);
        });
    }

    public void clearDepthTexture(GpuTextureView view, double depth) {
        withFramebuffer(view, () -> {
            GlStateManager._clearDepth(depth);
            GlStateManager._depthMask(true);
            GlStateManager._clear(GL11.GL_DEPTH_BUFFER_BIT, false);
        });
    }

    public void clearColorAndDepthTextures(GpuTextureView color, int argb, @Nullable GpuTextureView depth, double depthValue) {
        withFramebuffer(color, () -> {
            GlStateManager._clearColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f,
                    (argb >>> 24) / 255f);
            GlStateManager._colorMask(true, true, true, true);
            int bits = GL11.GL_COLOR_BUFFER_BIT;
            if (depth != null) {
                GlStateManager._clearDepth(depthValue);
                GlStateManager._depthMask(true);
                bits |= GL11.GL_DEPTH_BUFFER_BIT;
            }
            GlStateManager._clear(bits, false);
        });
    }

    /** Copies the color of {@code from} into the top-left corner of {@code to}. */
    public void copyColor(GpuTextureView from, GpuTextureView to, int width, int height) {
        int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.framebuffer());
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.framebuffer());
        GlStateManager._glBlitFrameBuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
    }

    private static void withFramebuffer(GpuTextureView view, Runnable action) {
        int previous = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, view.framebuffer());
        GlStateManager._disableScissorTest();
        action.run();
        if (scissor) GlStateManager._enableScissorTest();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous);
    }
}
