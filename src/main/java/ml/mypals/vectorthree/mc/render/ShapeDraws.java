package ml.mypals.vectorthree.mc.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.GpuTextureView;
import ml.mypals.vectorthree.mc.gpu.IndexType;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.BiConsumer;

/** Draws immediate geometry with a {@link DrawType} into the main target, or into the Iris bypass target when a pack is on. */
public final class ShapeDraws {
    private ShapeDraws() {}

    /**
     * Builds the vertices {@code geometry} emits under {@code positionMatrix} (the matrix RRK hands its shapes) and
     * draws them at once.
     */
    public static void submitCustomGeometry(Matrix4fc positionMatrix, DrawType type,
                                            BiConsumer<PoseStack.Pose, VertexConsumer> geometry) {
        VertexFormat format = type.pipeline().vertexFormat();
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(format.getVertexSize() * 64)) {
            BufferBuilder builder = new BufferBuilder(bytes, type.pipeline().topology().mode(), format);
            PoseStack poseStack = new PoseStack();
            poseStack.mulPose(new Matrix4f(positionMatrix));
            geometry.accept(poseStack.last(), builder);
            try (MeshData mesh = builder.build()) {
                if (mesh != null) draw(type, mesh);
            }
        }
    }

    public static void draw(DrawType type, MeshData mesh) {
        if (mesh.drawState().indexCount() == 0) return;
        RenderTarget target = IrisBypassTarget.targetFor(Minecraft.getInstance().getMainRenderTarget(), type.name());
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(() -> type.name(), Gpu.color(target),
                Optional.empty(), Gpu.depth(target), OptionalDouble.empty())) {
            draw(pass, type, mesh, RenderSystem.getModelViewMatrix());
        }
    }

    /** Draws {@code mesh} in a pass that is open already, under {@code modelView} and the current projection. */
    public static void draw(RenderPass pass, DrawType type, MeshData mesh, Matrix4fc modelView) {
        MeshData.DrawState state = mesh.drawState();
        if (state.indexCount() == 0) return;
        ByteBuffer indexData = mesh.indexBuffer();
        boolean ownIndices = indexData == null;
        IndexType indexType = state.indexType() == VertexFormat.IndexType.SHORT ? IndexType.SHORT : IndexType.INT;
        if (ownIndices) {
            indexData = sequentialIndices(state.mode(), state.vertexCount(), state.indexCount());
            indexType = IndexType.INT;
        }
        try (GpuBuffer vertices = Gpu.device().createBuffer(() -> type.name() + "/vertex", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
             GpuBuffer indices = Gpu.device().createBuffer(() -> type.name() + "/index", GpuBuffer.USAGE_INDEX, indexData)) {
            pass.setPipeline(type.pipeline());
            pass.setUniform("ModelViewMat", modelView);
            pass.setUniform("ProjMat", RenderSystem.getProjectionMatrix());
            pass.setUniform("TextureMat", new Matrix4f());
            pass.setUniform("ModelOffset", 0f, 0f, 0f);
            float[] color = RenderSystem.getShaderColor();
            pass.setUniform("ColorModulator", color[0], color[1], color[2], color[3]);
            for (DrawType.Texture texture : type.textures()) pass.bindTexture(texture.sampler(), texture.view().get(), texture.filter());
            pass.setVertexBuffer(0, vertices.slice());
            pass.setIndexBuffer(indices, indexType);
            pass.drawIndexed(state.indexCount(), 1, 0, 0, 0);
        } finally {
            if (ownIndices) MemoryUtil.memFree(indexData);
        }
    }

    public static void standardUniforms(RenderPass pass) {
        pass.setUniform("ModelViewMat", RenderSystem.getModelViewMatrix());
        pass.setUniform("ProjMat", RenderSystem.getProjectionMatrix());
        float[] color = RenderSystem.getShaderColor();
        pass.setUniform("ColorModulator", color[0], color[1], color[2], color[3]);
    }

    /** The indices of a quad (or triangle) list laid out vertex after vertex: 0 1 2 2 3 0 for every four vertices. */
    public static ByteBuffer sequentialIndices(VertexFormat.Mode mode, int vertexCount, int indexCount) {
        ByteBuffer data = MemoryUtil.memAlloc(indexCount * 4);
        for (int i = 0; i < indexCount; i++) {
            int index;
            if (mode == VertexFormat.Mode.QUADS) {
                int quad = i / 6, corner = i % 6;
                index = quad * 4 + switch (corner) { case 0 -> 0; case 1 -> 1; case 2 -> 2; case 3 -> 2; case 4 -> 3; default -> 0; };
            } else {
                index = i;
            }
            data.putInt(index);
        }
        data.flip();
        return data;
    }
}
