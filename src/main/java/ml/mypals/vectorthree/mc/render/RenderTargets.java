package ml.mypals.vectorthree.mc.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import ml.mypals.vectorthree.mc.gpu.Gpu;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public final class RenderTargets {
    private RenderTargets() {}

    /** Copies {@code source}'s color into {@code destination}, which must be at least as large. */
    public static void copyColor(RenderTarget source, RenderTarget destination) {
        RenderSystem.assertOnRenderThread();
        Gpu.device().createCommandEncoder().copyColor(Gpu.color(source), Gpu.color(destination),
                Math.min(source.width, destination.width), Math.min(source.height, destination.height));
    }

    /**
     * Runs {@code draw} with whatever it draws going to {@code target} instead of the framebuffer bound now.
     * A null {@code target} runs {@code draw} unchanged.
     */
    public static void drawInto(@Nullable RenderTarget target, Runnable draw) {
        if (target == null) {
            draw.run();
            return;
        }
        int framebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        target.bindWrite(true);
        try {
            draw.run();
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }
    }
}
