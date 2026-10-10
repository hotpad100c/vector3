package ml.mypals.vectorthree.mc.camera;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import com.mojang.blaze3d.pipeline.RenderTarget;
import ml.mypals.vectorthree.mc.gpu.GpuTextureView;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.render.RenderTargets;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Renders the world a second time from a keyframed camera, into a target of its own. The editor decides when and from where. */
public final class PreviewPass {
    public record Shot(Vec3 eye, Vec3 forward, Vec3 up, float fov, float aspect) {}

    private static @Nullable GameRenderer renderer;
    private static @Nullable RenderTarget image;
    private static boolean rendering;

    private PreviewPass() {}

    /** Called by the GameRenderer hook at the start of every frame. */
    public static void bind(GameRenderer gameRenderer) {
        renderer = gameRenderer;
    }

    public static boolean isRendering() {
        return rendering;
    }

    public static boolean mainTargetReady() {
        if (renderer == null) return false;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        return main.width > 0 && main.height > 0;
    }

    /** {@code applyCamera} moves the camera before the pass, {@code restoreCamera} puts everything back after it. */
    public static Shot render(Runnable applyCamera, Runnable restoreCamera) {
        GameRenderer renderer = PreviewPass.renderer;
        DeltaTracker deltaTracker = Minecraft.getInstance().getTimer();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        rendering = true;
        EditorOverlays.hide();
        try {
            applyCamera.run();
            renderer.render(deltaTracker, true);
            Camera camera = renderer.getMainCamera();
            Shot shot = new Shot(camera.getPosition(), new Vec3(camera.getLookVector()), new Vec3(camera.getUpVector()),
                    ml.mypals.vectorthree.mc.camera.Cameras.fov(camera), (float) main.width / main.height);
            if (image == null || image.width != main.width || image.height != main.height) {
                release();
                image = Gpu.target("vector3_camera_preview", main.width, main.height, false, GpuFormat.RGBA8_UNORM);
            }
            RenderTargets.copyColor(main, image);
            return shot;
        } finally {
            EditorOverlays.restore();
            restoreCamera.run();
            rendering = false;
        }
    }

    public static @Nullable GpuTextureView textureView() {
        return image == null ? null : Gpu.color(image);
    }

    public static float aspect() {
        return image == null ? 1 : (float) image.width / Math.max(1, image.height);
    }

    public static void release() {
        if (image != null) {
            image.destroyBuffers();
            image = null;
        }
    }
}
