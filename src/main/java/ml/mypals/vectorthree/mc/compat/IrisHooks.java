package ml.mypals.vectorthree.mc.compat;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import ml.mypals.vectorthree.mc.shape.model.ObjPbrTexture;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisProgram;
import net.irisshaders.iris.api.v0.IrisShadowProgram;
import net.irisshaders.iris.api.v0.IrisShadowRenderCallback;
import net.irisshaders.iris.pbr.loader.PBRTextureLoaderRegistry;
import net.irisshaders.iris.vertices.ImmediateState;
import net.irisshaders.iris.vertices.IrisVertexFormats;
import net.irisshaders.iris.vertices.NormI8;
import net.irisshaders.iris.vertices.NormalHelper;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

// Links against Iris; only reached through IrisCompat once Iris is known to be loaded.
final class IrisHooks {
    private IrisHooks() {}

    // Iris looks PBR maps up by the texture's class; OBJ textures carry theirs (see ObjPbrTexture).
    static void registerObjPbr() {
        PBRTextureLoaderRegistry.INSTANCE.register(
                ObjPbrTexture.class, (texture, resources, consumer) -> {
                    var normal = texture.loadNormal();
                    if (normal != null) consumer.acceptNormalTexture(normal);
                    var specular = texture.loadSpecular();
                    if (specular != null) consumer.acceptSpecularTexture(specular);
                });
    }

    static boolean isRenderingShadowPass() {
        return IrisApi.getInstance().isRenderingShadowPass();
    }

    static boolean isPackInUse() {
        return Iris.isPackInUseQuick();
    }

    static void assignPipeline(RenderPipeline pipeline, IrisCompat.Program program) {
        IrisApi.getInstance().assignPipeline(pipeline, switch (program) {
            case ENTITIES_TRANSLUCENT -> IrisProgram.ENTITIES_TRANSLUCENT;
            case PARTICLES_TRANSLUCENT -> IrisProgram.PARTICLES_TRANSLUCENT;
            case LINES -> IrisProgram.LINES;
        });
    }

    // Iris 0.4 introduced the shadow pass API; on anything older these are no-ops, so the shape simply casts no
    // shadow instead of the mod failing to load.
    static void assignPipelineShadow(RenderPipeline pipeline, IrisCompat.ShadowProgram program) {
        if (IrisApi.getInstance().getMinorApiRevision() < 4) return;
        IrisApi.getInstance().assignPipelineShadow(pipeline, switch (program) {
            case ENTITIES -> IrisShadowProgram.SHADOW_ENTITIES;
        });
    }

    // The callback is invoked from Iris's shadow pass, so the wrapper only forwards; the hook itself is kept free
    // of Iris types because IrisCompat may be loaded without Iris.
    static void registerShadowRenderCallback(IrisCompat.ObjShadowHook hook) {
        if (IrisApi.getInstance().getMinorApiRevision() < 4) return;
        IrisApi.getInstance().registerShadowRenderCallback(
                (modelView, projection, cameraX, cameraY, cameraZ, tickDelta) ->
                        hook.renderShadow(modelView, projection, cameraX, cameraY, cameraZ, tickDelta));
    }

    static boolean bypass() { return ImmediateState.bypass; }
    static void setBypass(boolean bypass) { ImmediateState.bypass = bypass; }
    static boolean isRenderingLevel() { return ImmediateState.isRenderingLevel; }
    static void setRenderingLevel(boolean renderingLevel) { ImmediateState.isRenderingLevel = renderingLevel; }
    static boolean skipExtension() { return ImmediateState.skipExtension.get(); }

    static void writeFaceNormals(MeshData mesh) {
        MeshData.DrawState state = mesh.drawState();
        VertexFormat format = state.format();
        if (!format.equals(IrisVertexFormats.TERRAIN) || state.primitiveTopology() != PrimitiveTopology.QUADS) return;
        int position = IrisVertexFormats.getOffset(format, "Position");
        int normal = IrisVertexFormats.getOffset(format, "Normal");
        if (position < 0 || normal < 0) return;
        int stride = format.getVertexSize();
        long base = MemoryUtil.memAddress(mesh.vertexBuffer());
        float[] p = new float[12];
        Vector3f face = new Vector3f();
        for (int quad = 0; quad + 4 <= state.vertexCount(); quad += 4) {
            for (int i = 0; i < 4; i++) {
                long at = base + (long) (quad + i) * stride + position;
                p[i * 3] = MemoryUtil.memGetFloat(at);
                p[i * 3 + 1] = MemoryUtil.memGetFloat(at + 4);
                p[i * 3 + 2] = MemoryUtil.memGetFloat(at + 8);
            }
            NormalHelper.computeFaceNormalManual(face, p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8], p[9], p[10], p[11]);
            int packed = NormI8.pack(face.x, face.y, face.z, 0.0f);
            for (int i = 0; i < 4; i++) MemoryUtil.memPutInt(base + (long) (quad + i) * stride + normal, packed);
        }
    }
}
