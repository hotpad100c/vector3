package ml.mypals.vectorthree.mc.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mc.compat.IrisCompat;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.BlendFunction;
import ml.mypals.vectorthree.mc.gpu.ColorTargetState;
import ml.mypals.vectorthree.mc.gpu.CompareOp;
import ml.mypals.vectorthree.mc.gpu.DepthStencilState;
import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.PrimitiveTopology;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import net.minecraft.client.Minecraft;
import org.joml.Vector4f;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * With a shader pack on, vector3's own draws would land in the pack's gbuffers unlit and out of place, so they go to
 * a target of their own instead, which is blended over the finished frame afterwards.
 */
public final class IrisBypassTarget {
    public static boolean debugShowOnly = false;
    /** Shape#customData key: true for a vanilla-content shape (item/block/entity) drawn in the bypass pass. */
    public static final String SHAPE_FLAG = "vector3:bypass_shaders";

    private static RenderTarget target;
    private static boolean preparedThisFrame;
    private static boolean usedThisFrame;
    private static int redirectCallsThisFrame;
    private static int lastLoggedRedirectCalls = -1;
    private static final StringBuilder redirectLabelsThisFrame = new StringBuilder();
    private static String lastLoggedRedirectLabels = "";

    private static int bypassDepth;
    private static boolean bypassApplied;
    private static boolean bypassSaved;
    private static int featureRouteDepth;
    private static boolean mainDepthChanged;
    private static RenderPipeline depthMergePipeline, blitPipeline;

    private IrisBypassTarget() {}

    // The UI layer is drawn after the level, where the shader pack no longer applies.
    public static boolean isActive() {
        return IrisCompat.isPackInUse() && !ScreenLayer.isRendering();
    }

    public static void beginIrisBypass() {
        if (bypassDepth++ == 0) {
            bypassApplied = isActive();
            if (bypassApplied) {
                bypassSaved = IrisCompat.bypass();
                IrisCompat.setBypass(true);
            }
        }
    }

    public static void endIrisBypass() {
        if (bypassDepth > 0 && --bypassDepth == 0 && bypassApplied) {
            IrisCompat.setBypass(bypassSaved);
            bypassApplied = false;
        }
    }

    public static boolean isBypassing() {
        return bypassDepth > 0 && bypassApplied;
    }

    public static RenderTarget targetFor(RenderTarget main, String label) {
        if (TextGlow.isRouting()) return TextGlow.prepareForDraw();
        return IrisCompat.isPackInUse() && !ScreenLayer.isRendering() ? prepareForDraw(label) : main;
    }

    /** Runs a draw of the shape's own content: any pack is bypassed for it and its output goes to the bypass target. */
    public static void renderFeatures(Runnable draw) {
        beginIrisBypass();
        featureRouteDepth++;
        try {
            draw.run();
        } finally {
            featureRouteDepth--;
            endIrisBypass();
        }
    }

    public static boolean isRoutingFeatures() {
        return featureRouteDepth > 0 && isBypassing();
    }

    public static RenderTarget prepareForDraw() {
        return prepareForDraw("?");
    }

    public static RenderTarget prepareForDraw(String label) {
        ensureTarget();
        if (debugShowOnly) {
            if (!redirectLabelsThisFrame.isEmpty()) redirectLabelsThisFrame.append(',');
            redirectLabelsThisFrame.append(label);
        }
        if (!preparedThisFrame) {
            Vector4f clearColor = debugShowOnly ? new Vector4f(1, 0, 1, 1) : new Vector4f(0, 0, 0, 0);
            int argb = (int) (clearColor.w * 255) << 24 | (int) (clearColor.x * 255) << 16
                    | (int) (clearColor.y * 255) << 8 | (int) (clearColor.z * 255);
            Gpu.device().createCommandEncoder().clearColorAndDepthTextures(Gpu.color(target), argb, Gpu.depth(target), 1.0);
            target.copyDepthFrom(Minecraft.getInstance().getMainRenderTarget());
            preparedThisFrame = true;
            mainDepthChanged = false;
        } else if (mainDepthChanged) {
            mergeMainDepth();
            mainDepthChanged = false;
        }
        usedThisFrame = true;
        redirectCallsThisFrame++;
        return target;
    }

    public static void markMainDepthChanged() {
        if (preparedThisFrame) mainDepthChanged = true;
    }

    private static void mergeMainDepth() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (!main.useDepth) return;
        if (depthMergePipeline == null) {
            depthMergePipeline = RenderPipeline.register(RenderPipeline.builder()
                    .withLocation(Mod.id("pipeline/bypass_depth_merge"))
                    .withVertexShader("core/screenquad")
                    .withFragmentShader(Mod.id("core/blit_depth"))
                    .withBindGroupLayout(BindGroupLayout.builder().withSampler("InSampler").build())
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_NONE))
                    .withDepthStencilState(DepthStencilState.DEFAULT)
                    .build());
        }
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(() -> "vector3_bypass_depth_merge",
                Gpu.color(target), Optional.empty(), Gpu.depth(target), OptionalDouble.empty())) {
            pass.setPipeline(depthMergePipeline);
            pass.bindTexture("InSampler", Gpu.depth(main), Gpu.nearest());
            pass.draw(3, 1, 0, 0);
        }
    }

    public static void blitToMain() {
        String labels = redirectLabelsThisFrame.toString();
        if (debugShowOnly && (redirectCallsThisFrame != lastLoggedRedirectCalls || !labels.equals(lastLoggedRedirectLabels))) {
            lastLoggedRedirectCalls = redirectCallsThisFrame;
            lastLoggedRedirectLabels = labels;
            Mod.LOGGER.info("[IrisBypassTarget] redirected {} time(s) this frame (usedThisFrame={}, sources=[{}])",
                    redirectCallsThisFrame, usedThisFrame, labels);
        }
        redirectLabelsThisFrame.setLength(0);
        if (target != null && usedThisFrame) {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (debugShowOnly) {
                RenderTargets.copyColor(target, main);
            } else {
                blend(main);
            }
        }
        preparedThisFrame = false;
        mainDepthChanged = false;
        usedThisFrame = false;
        redirectCallsThisFrame = 0;
    }

    // The target holds colour already multiplied by its alpha, so it is laid over the frame with ONE / ONE_MINUS_SRC_ALPHA.
    private static void blend(RenderTarget main) {
        if (blitPipeline == null) {
            blitPipeline = RenderPipeline.register(RenderPipeline.builder()
                    .withLocation(Mod.id("pipeline/bypass_blit"))
                    .withVertexShader("core/screenquad")
                    .withFragmentShader(Mod.id("core/bypass_blit"))
                    .withBindGroupLayout(BindGroupLayout.builder().withSampler("InSampler").withSampler("DepthSampler").build())
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .withColorTargetState(new ColorTargetState(Optional.of(new BlendFunction(1, 771, 1, 771)),
                            GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
                    .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, true))
                    .build());
        }
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(() -> "vector3_bypass_blit",
                Gpu.color(main), Optional.empty(), Gpu.depth(main), OptionalDouble.empty())) {
            pass.setPipeline(blitPipeline);
            pass.bindTexture("InSampler", Gpu.color(target), Gpu.nearest());
            pass.bindTexture("DepthSampler", Gpu.depth(target), Gpu.nearest());
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void ensureTarget() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int width = Math.max(1, main.width);
        int height = Math.max(1, main.height);
        if (target == null) {
            target = Gpu.target("vector3_iris_bypass", width, height, true, GpuFormat.RGBA8_UNORM);
        } else if (target.width != width || target.height != height) {
            target.resize(width, height, false);
        }
    }
}
