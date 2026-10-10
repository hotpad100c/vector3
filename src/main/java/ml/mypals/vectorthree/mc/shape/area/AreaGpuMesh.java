package ml.mypals.vectorthree.mc.shape.area;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.IndexType;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.render.ShapeDraws;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/** Block quads on the GPU, drawn with sequential quad indices. */
final class AreaGpuMesh {
    private static final int VERTEX_USAGE = GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST;

    private GpuBuffer vertexBuffer;
    private GpuBuffer indexBuffer;
    private int indexCount;
    private int indexCapacity;

    void upload(MeshData mesh) {
        close();
        if (mesh == null) return;
        try {
            MeshData.DrawState drawState = mesh.drawState();
            indexCount = drawState.indexCount();
            vertexBuffer = Gpu.device().createBuffer(() -> "vector3_area/vertex", VERTEX_USAGE, mesh.vertexBuffer());
            ensureIndices();
        } finally {
            mesh.close();
        }
    }

    /** Like upload, but writes into the current buffer when it is big enough, so a mesh rebuilt every frame
     *  doesn't allocate a new one each time. */
    void uploadReusing(MeshData mesh) {
        if (mesh == null) {
            indexCount = 0;
            return;
        }
        try {
            ByteBuffer bytes = mesh.vertexBuffer();
            int size = bytes.remaining();
            if (vertexBuffer == null || vertexBuffer.size() < size) {
                if (vertexBuffer != null) vertexBuffer.close();
                vertexBuffer = Gpu.device().createBuffer(() -> "vector3_area/vertex", VERTEX_USAGE,
                        Math.max(size + size / 2, 1 << 16));
            }
            Gpu.device().createCommandEncoder().writeToBuffer(vertexBuffer.slice(0, size), bytes);
            indexCount = mesh.drawState().indexCount();
            ensureIndices();
        } finally {
            mesh.close();
        }
    }

    private void ensureIndices() {
        if (indexCount == 0 || indexBuffer != null && indexCapacity >= indexCount) return;
        if (indexBuffer != null) indexBuffer.close();
        ByteBuffer data = ShapeDraws.sequentialIndices(VertexFormat.Mode.QUADS, indexCount / 6 * 4, indexCount);
        try {
            indexBuffer = Gpu.device().createBuffer(() -> "vector3_area/index", GpuBuffer.USAGE_INDEX, data);
            indexCapacity = indexCount;
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    boolean isEmpty() {
        return vertexBuffer == null || indexCount == 0;
    }

    GpuBuffer vertexBuffer() { return vertexBuffer; }
    int indexCount() { return indexCount; }

    void draw(RenderPass pass) {
        if (isEmpty()) return;
        pass.setVertexBuffer(0, vertexBuffer.slice());
        pass.setIndexBuffer(indexBuffer, IndexType.INT);
        pass.drawIndexed(indexCount, 1, 0, 0, 0);
    }

    void close() {
        if (vertexBuffer != null) {
            vertexBuffer.close();
            vertexBuffer = null;
        }
        if (indexBuffer != null) {
            indexBuffer.close();
            indexBuffer = null;
        }
        indexCount = 0;
        indexCapacity = 0;
    }
}
