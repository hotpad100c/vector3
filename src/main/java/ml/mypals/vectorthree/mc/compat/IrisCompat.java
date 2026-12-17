package ml.mypals.vectorthree.mc.compat;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.loader.api.FabricLoader;
import org.joml.Matrix4f;

/**
 * The only way the rest of the mod reaches Iris. Every call checks {@link #LOADED} first, so IrisHooks
 * (which links against Iris) is never loaded when Iris isn't installed.
 */
public final class IrisCompat {
    public static final boolean LOADED = FabricLoader.getInstance().isModLoaded("iris");

    public enum Program { ENTITIES_TRANSLUCENT, PARTICLES_TRANSLUCENT, LINES }

    public enum ShadowProgram { ENTITIES }

    /**
     * Draws one frame of custom geometry into Iris's shadow map. Called from Iris's shadow pass, after the opaque
     * terrain: the matrices are the shadow pass's own, and anything drawn ends up in the shadow framebuffer.
     */
    @FunctionalInterface
    public interface ObjShadowHook {
        void renderShadow(Matrix4f modelView, Matrix4f projection, double cameraX, double cameraY, double cameraZ,
                float tickDelta);
    }

    private IrisCompat() {}

    public static void registerObjPbr() {
        if (LOADED) IrisHooks.registerObjPbr();
    }

    public static boolean isRenderingShadowPass() {
        return LOADED && IrisHooks.isRenderingShadowPass();
    }

    public static boolean isPackInUse() {
        return LOADED && IrisHooks.isPackInUse();
    }

    public static void assignPipeline(RenderPipeline pipeline, Program program) {
        if (LOADED) IrisHooks.assignPipeline(pipeline, program);
    }

    public static void assignPipelineShadow(RenderPipeline pipeline, ShadowProgram program) {
        if (LOADED) IrisHooks.assignPipelineShadow(pipeline, program);
    }

    public static void registerShadowCallback(ObjShadowHook hook) {
        if (LOADED) IrisHooks.registerShadowRenderCallback(hook);
    }

    public static boolean bypass() {
        return LOADED && IrisHooks.bypass();
    }

    public static void setBypass(boolean bypass) {
        if (LOADED) IrisHooks.setBypass(bypass);
    }

    public static boolean isRenderingLevel() {
        return LOADED && IrisHooks.isRenderingLevel();
    }

    public static void setRenderingLevel(boolean renderingLevel) {
        if (LOADED) IrisHooks.setRenderingLevel(renderingLevel);
    }

    public static boolean skipExtension() {
        return LOADED && IrisHooks.skipExtension();
    }

    /**
     * Iris writes a quad's face normal into a widened mesh only while ImmediateState.isRenderingLevel is set, which
     * only the main thread can rely on; a mesh built on a worker gets the normals the main thread's build would have.
     */
    public static void writeFaceNormals(MeshData mesh) {
        if (LOADED && mesh != null) IrisHooks.writeFaceNormals(mesh);
    }
}
