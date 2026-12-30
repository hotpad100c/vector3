package ml.mypals.vectorthree.mcp.tools;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import ml.mypals.vectorthree.fb.camera.CameraPreview;
import ml.mypals.vectorthree.mc.camera.PreviewPass;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.game.Editor;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.language.I18n;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public final class ViewTools {
    private ViewTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("screenshot",
                "Captures the viewport as a PNG so you can check your work. view=main is the editor view (with gizmos); view=camera renders the keyframed camera's shot, as exported, through the Camera Preview window (opened automatically; needs a camera track). Optionally seeks to a tick first.",
                Schema.object().integer("tick", "Seek to this tick first", false)
                        .choice("view", "Which image, default main", false, "main", "camera")
                        .integer("max_width", "Downscale to at most this width, default 960", false)
                        .integer("settle_ticks", "Client ticks to wait before capturing, default 4", false),
                ViewTools::screenshot);
    }

    private static ToolResult screenshot(Args args) throws Exception {
        if (!args.string("view", "main").equals("camera")) return capture(args, false);
        boolean shaders = ClientThread.call(() -> {
            boolean before = CameraPreview.withShaders();
            CameraPreview.setWithShaders(true);
            CameraPreview.setOpen(true);
            return before;
        });
        try {
            return capture(args, true);
        } finally {
            ClientThread.run(() -> CameraPreview.setWithShaders(shaders));
        }
    }

    private static ToolResult capture(Args args, boolean camera) throws Exception {
        if (args.has("tick")) ReplayTools.seek(args.integer("tick"));
        ClientThread.run(Editor::server);
        ClientThread.waitTicks(args.integer("settle_ticks", 4));
        if (camera) {
            long renders = CameraPreview.renders();
            ClientThread.waitUntil(() -> CameraPreview.renders() >= renders + 2 || CameraPreview.problem() != null, 5_000, "the camera preview");
            String problem = ClientThread.call(CameraPreview::problem);
            if (problem != null) throw new ToolException("Camera preview unavailable: " + I18n.get(problem));
        }
        int maxWidth = Math.max(64, args.integer("max_width", 960));
        CompletableFuture<byte[]> png = new CompletableFuture<>();
        ClientThread.run(() -> {
            RenderTarget target = camera ? PreviewPass.target() : Minecraft.getInstance().gameRenderer.mainRenderTarget();
            if (target == null) throw new ToolException("The camera preview has no image yet");
            Screenshot.takeScreenshot(target, image -> {
                try {
                    png.complete(encode(image, maxWidth));
                } catch (Throwable throwable) {
                    png.completeExceptionally(throwable);
                } finally {
                    image.close();
                }
            });
        });
        return new ToolResult().addImage(ClientThread.await(png, 15_000));
    }

    private static byte[] encode(NativeImage image, int maxWidth) throws IOException {
        Path file = Files.createTempFile("vector3-mcp", ".png");
        try {
            if (image.getWidth() > maxWidth) {
                int height = Math.max(1, Math.round(image.getHeight() * (maxWidth / (float) image.getWidth())));
                try (NativeImage scaled = new NativeImage(maxWidth, height, false)) {
                    image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), scaled);
                    scaled.writeToFile(file);
                }
            } else {
                image.writeToFile(file);
            }
            return Files.readAllBytes(file);
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
