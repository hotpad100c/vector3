package ml.mypals.vectorthree.mc.shape.area;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.IndexType;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import org.joml.Vector3fc;

/** Translucent block quads, whose indices are sorted back to front for the view point every frame. */
final class AreaTranslucentGpuMesh {
    private static final int VERTEX_USAGE = GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST;
    private static final int INDEX_USAGE = GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST;

    private GpuBuffer vertexBuffer;
    private GpuBuffer indexBuffer;
    private MeshData.SortState sortState;
    private VertexFormat.IndexType indexType = VertexFormat.IndexType.SHORT;
    private int indexCount;

    void upload(MeshData mesh) {
        close();
        if (mesh == null) return;
        try {
            MeshData.DrawState drawState = mesh.drawState();
            indexCount = drawState.indexCount();
            indexType = drawState.indexType();
            if (indexCount == 0 || drawState.mode() != VertexFormat.Mode.QUADS) return;
            try (ByteBufferBuilder scratch = new ByteBufferBuilder(indexCount * indexType.bytes)) {
                sortState = mesh.sortQuads(scratch, VertexSorting.DISTANCE_TO_ORIGIN);
                if (sortState == null) return;
                vertexBuffer = Gpu.device().createBuffer(() -> "vector3_area/translucent_vertex", VERTEX_USAGE, mesh.vertexBuffer());
                indexBuffer = Gpu.device().createBuffer(() -> "vector3_area/translucent_index", INDEX_USAGE, mesh.indexBuffer());
            }
        } finally {
            mesh.close();
        }
    }

    boolean isEmpty() {
        return vertexBuffer == null || indexBuffer == null || sortState == null || indexCount == 0;
    }

    void resort(Vector3fc meshSpaceViewPoint) {
        try (ByteBufferBuilder scratch = new ByteBufferBuilder(indexCount * indexType.bytes);
             ByteBufferBuilder.Result sorted = sortState.buildSortedIndexBuffer(scratch, VertexSorting.byDistance(new org.joml.Vector3f(meshSpaceViewPoint)))) {
            if (sorted != null) Gpu.device().createCommandEncoder().writeToBuffer(indexBuffer.slice(), sorted.byteBuffer());
        }
    }

    void draw(RenderPass pass) {
        if (isEmpty()) return;
        pass.setVertexBuffer(0, vertexBuffer.slice());
        pass.setIndexBuffer(indexBuffer, indexType == VertexFormat.IndexType.SHORT ? IndexType.SHORT : IndexType.INT);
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
        sortState = null;
        indexCount = 0;
    }
}
