package ml.mypals.vectorthree.mc.shape.media;

import ml.mypals.vectorthree.core.Mod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ml.mypals.vectorthree.core.port.Ports;
import ml.mypals.vectorthree.core.shape.media.VideoFrame;
import ml.mypals.vectorthree.core.shape.media.VideoResolution;
import ml.mypals.ryansrenderingkit.builders.vertexBuilders.VertexBuilder;
import ml.mypals.ryansrenderingkit.shape.Shape;
import ml.mypals.ryansrenderingkit.shape.basics.tags.EmptyMesh;
import ml.mypals.ryansrenderingkit.utils.Helpers;
import ml.mypals.vectorthree.mc.compat.IrisCompat;
import ml.mypals.vectorthree.mc.render.ScreenLayer;
import ml.mypals.vectorthree.mc.render.ShapeExit;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.awt.Color;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VideoShape extends Shape implements EmptyMesh {
    public static final int TICKS_PER_SECOND = 20;
    private static final long EXPORT_WAIT_MILLIS = 15_000;
    private static final Set<VideoShape> LIVE = ConcurrentHashMap.newKeySet();
    private static double exportedTick = Double.NaN;

    private final String file;
    private final VideoFrameSource source;
    private final VideoResolution resolution = new VideoResolution();
    private Identifier textureId;
    private DynamicTexture texture;
    private int level = VideoResolution.COARSEST;
    private float aspect = 1.0f;
    private boolean sized;
    private int videoStartTick;
    private boolean autoPlay = true;
    private boolean loop = true;
    private float playbackSeconds;

    public VideoShape(String file, Color color, boolean seeThrough) {
        super(RenderingType.BATCH, transformer -> {}, color, Vec3.ZERO, seeThrough);
        this.file = file;
        source = VideoFrameSource.open(file);
        if (source != null) LIVE.add(this);
        generateRawGeometry(false);
    }

    public void setPlayback(int videoStartTick, boolean autoPlay, boolean loop, float playbackSeconds) {
        this.videoStartTick = videoStartTick;
        this.autoPlay = autoPlay;
        this.loop = loop;
        this.playbackSeconds = playbackSeconds;
    }

    public double duration() {
        return source == null ? 0 : source.duration();
    }

    @Override
    protected void generateRawGeometry(boolean regenerate) {
        float halfWidth = aspect * 0.5f;
        modelVertexes = List.of(new Vec3(-halfWidth, -0.5, 0), new Vec3(halfWidth, -0.5, 0),
                new Vec3(halfWidth, 0.5, 0), new Vec3(-halfWidth, 0.5, 0));
        indexBuffer = new int[] {0, 1, 2, 0, 2, 3};
    }

    @Override
    protected void drawInternal(VertexBuilder builder) {
        if (source == null) return;
        boolean exporting = Ports.clock().exporting();
        // An export renders on its own schedule, so it waits for the decoder instead of showing what is ready.
        if (exporting && !source.isReady()) source.awaitOpen(EXPORT_WAIT_MILLIS);
        if (!source.isReady()) {
            if (!exporting || source.failed()) drawProgress(builder, source.failed());
            return;
        }
        if (!sized) {
            sized = true;
            aspect = (float) source.width() / source.height();
            generateRawGeometry(true);
        }
        if (exporting) requestExportFrames();
        else exportedTick = Double.NaN;
        source.request(videoSeconds(), exporting ? 0 : wantedLevel(builder.getPositionMatrix()), exporting);
        if (exporting) source.awaitServed(EXPORT_WAIT_MILLIS);
        VideoFrame frame = source.pollFrame();
        if (frame != null) upload(frame);
        if (texture == null) {
            if (!exporting) drawProgress(builder, false);
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        SubmitNodeStorage submits = new SubmitNodeStorage();
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(builder.getPositionMatrix());
        int argb = baseColor.getRGB();
        float halfWidth = aspect * 0.5f;
        submits.submitCustomGeometry(poseStack, ShapeTrackRegistry.imageType(textureId, seeThrough),
                (pose, consumer) -> quad(pose, consumer, halfWidth, argb));
        ShapeExit.portal(() -> Helpers.renderFeatures(minecraft, submits));
        if (!exporting && source.isLoading()) drawProgress(builder, false);
    }

    // Asking every video before waiting for the first lets them decode at the same time.
    private static void requestExportFrames() {
        double tick = Ports.clock().effectTick();
        if (tick == exportedTick) return;
        exportedTick = tick;
        for (VideoShape shape : LIVE) {
            if (shape.enabled() && shape.source.isReady()) shape.source.request(shape.videoSeconds(), 0, true);
        }
    }

    private double videoSeconds() {
        double duration = source.duration();
        if (!autoPlay) return duration > 0 ? Math.clamp(playbackSeconds, 0, duration) : Math.max(0, playbackSeconds);
        double seconds = Math.max(0, (Ports.clock().effectTick() - videoStartTick) / (double) TICKS_PER_SECOND);
        if (duration <= 0) return seconds;
        return loop ? seconds % duration : Math.min(seconds, duration);
    }

    private int wantedLevel(Matrix4f model) {
        if (IrisCompat.isRenderingShadowPass()) return level;
        level = resolution.update(source.height(), screenHeight(model), System.nanoTime());
        return level;
    }

    private double screenHeight(Matrix4f model) {
        Minecraft minecraft = Minecraft.getInstance();
        int targetHeight = minecraft.gameRenderer.mainRenderTarget().height;
        double unit = Math.max(model.getColumn(0, new Vector3f()).length(), model.getColumn(1, new Vector3f()).length());
        if (ScreenLayer.isRendering()) return unit * targetHeight / ScreenLayer.HEIGHT;
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewStack()).mul(model);
        float nearest = Float.MAX_VALUE, farthest = -Float.MAX_VALUE;
        for (Vec3 corner : modelVertexes) {
            float depth = -view.transformPosition(corner.toVector3f()).z;
            nearest = Math.min(nearest, depth);
            farthest = Math.max(farthest, depth);
        }
        if (farthest <= 0) return 0;
        Matrix4f projection = minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.projectionMatrix;
        return unit * Math.abs(projection.m11()) * targetHeight / 2 / Math.max(nearest, 0.05f);
    }

    private void upload(VideoFrame frame) {
        NativeImage pixels = texture == null ? null : texture.getPixels();
        boolean resized = pixels == null || pixels.getWidth() != frame.width() || pixels.getHeight() != frame.height();
        if (resized) {
            texture = new DynamicTexture(() -> "Vector3 video " + file, frame.width(), frame.height(), false);
            pixels = texture.getPixels();
        }
        MemoryUtil.memIntBuffer(pixels.getPointer(), frame.width() * frame.height()).put(0, frame.pixels(), 0, frame.width() * frame.height());
        texture.upload();
        if (resized) {
            if (textureId == null) textureId = Mod.id("local_video/" + UUID.randomUUID());
            Minecraft.getInstance().getTextureManager().register(textureId, texture);
        }
    }

    private static final int TRACK = 0x90181818, FILL = 0xE650C8FF, FAILED = 0xE6E04040;
    private static Identifier white;

    private void drawProgress(VertexBuilder builder, boolean failed) {
        float halfWidth = aspect * 0.5f * 0.8f, y = sized ? -0.5f + 0.08f : 0, half = 0.03f;
        float sweep = (System.nanoTime() % 1_400_000_000L) / 1_400_000_000f;
        float segment = 0.3f, start = -segment + sweep * (1 + segment);
        float from = -halfWidth + Math.max(0, start) * halfWidth * 2;
        float to = -halfWidth + Math.min(1, start + segment) * halfWidth * 2;
        SubmitNodeStorage submits = new SubmitNodeStorage();
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(builder.getPositionMatrix());
        submits.submitCustomGeometry(poseStack, ShapeTrackRegistry.imageType(white(), seeThrough), (pose, consumer) -> {
            box(consumer, pose, -halfWidth, y - half, -half, halfWidth, y + half, half, TRACK);
            float grow = 0.004f;
            if (failed) box(consumer, pose, -halfWidth - grow, y - half - grow, -half - grow, halfWidth + grow, y + half + grow, half + grow, FAILED);
            else if (to > from) box(consumer, pose, from, y - half - grow, -half - grow, to, y + half + grow, half + grow, FILL);
        });
        ShapeExit.portal(() -> Helpers.renderFeatures(Minecraft.getInstance(), submits));
    }

    private static Identifier white() {
        if (white == null) {
            white = Mod.id("video_progress_white");
            DynamicTexture texture = new DynamicTexture(() -> "Vector3 video progress", 1, 1, false);
            texture.getPixels().setPixelABGR(0, 0, 0xFFFFFFFF);
            texture.upload();
            Minecraft.getInstance().getTextureManager().register(white, texture);
        }
        return white;
    }

    private static void box(VertexConsumer c, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        face(c, p, argb, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        face(c, p, argb, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
        face(c, p, argb, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
        face(c, p, argb, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        face(c, p, argb, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);
        face(c, p, argb, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
    }

    private static void face(VertexConsumer c, PoseStack.Pose p, int argb, float... v) {
        for (int i = 0; i < 12; i += 3) c.addVertex(p, v[i], v[i + 1], v[i + 2]).setUv(0, 0).setColor(argb);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer consumer, float halfWidth, int argb) {
        vertex(consumer, pose, -halfWidth, -0.5f, 0, 1, argb);
        vertex(consumer, pose, halfWidth, -0.5f, 1, 1, argb);
        vertex(consumer, pose, halfWidth, 0.5f, 1, 0, argb);
        vertex(consumer, pose, -halfWidth, 0.5f, 0, 0, argb);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose,
            float x, float y, float u, float v, int argb) {
        consumer.addVertex(pose, x, y, 0).setUv(u, v).setColor(argb);
    }

    @Override
    public void discard() {
        LIVE.remove(this);
        if (source != null) source.close();
        if (textureId != null) Minecraft.getInstance().getTextureManager().release(textureId);
        super.discard();
    }
}
