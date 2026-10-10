package ml.mypals.vectorthree.mc.shape.area;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import java.util.ArrayList;
import java.util.List;

final class AreaBaker {
    /** Split so AreaShape can draw solid/cutout unsorted and re-sort the translucent bucket per frame. The outline is
     *  kept CPU-side (position and uv only) because it is replayed into the entity outline buffer every frame. */
    record Result(MeshData solidMesh, MeshData cutoutMesh, MeshData translucentMesh,
            List<OutlineVertex> outlineVertices, List<BlockEntity> blockEntities, int blockCount) {}

    record OutlineVertex(float x, float y, float z, float u, float v) {}

    private final List<ByteBufferBuilder> buffers = new ArrayList<>();

    AreaBaker() {}

    /** The meshes of a result read these buffers, so they stay open until the result has been uploaded. */
    void close() {
        buffers.forEach(ByteBufferBuilder::close);
        buffers.clear();
    }

    Result bake(ClientLevel level, BlockPos min, BlockPos max) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockRenderDispatcher dispatcher = minecraft.getBlockRenderer();
        ModelBlockRenderer modelRenderer = dispatcher.getModelRenderer();
        ByteBufferBuilder solidBytes = new ByteBufferBuilder(2048), cutoutBytes = new ByteBufferBuilder(2048),
                translucentBytes = new ByteBufferBuilder(2048);
        buffers.addAll(List.of(solidBytes, cutoutBytes, translucentBytes));
        BufferBuilder solidBuilder = new BufferBuilder(solidBytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        BufferBuilder cutoutBuilder = new BufferBuilder(cutoutBytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        BufferBuilder translucentBuilder = new BufferBuilder(translucentBytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        // Every quad goes to one target whatever its layer: the outline is a single silhouette of the whole bake.
        OutlineCapture outlineCapture = new OutlineCapture();
        List<BlockEntity> blockEntities = new ArrayList<>();
        int[] blockCount = {0};
        RandomSource random = RandomSource.create();
        PoseStack poseStack = new PoseStack();

        // Reads outside the region as air, so a block at the boundary doesn't cull its outward face against a real
        // neighbour that won't exist at the destination.
        AreaBakeView view = new AreaBakeView(level, min, max);
        try {
            // AreaSuppression already covers this region by the time a re-bake runs; without bypassing, the bake
            // would suppress its own source content right back out of the mesh it is building.
            AreaSuppression.bypassing(() -> {
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                for (int x = min.getX(); x <= max.getX(); x++) {
                    for (int y = min.getY(); y <= max.getY(); y++) {
                        for (int z = min.getZ(); z <= max.getZ(); z++) {
                            pos.set(x, y, z);
                            BlockState state = view.getBlockState(pos);
                            if (!state.isAir() && state.getRenderShape() == RenderShape.MODEL) {
                                BakedModel model = dispatcher.getBlockModel(state);
                                RenderType layer = ItemBlockRenderTypes.getChunkRenderType(state);
                                VertexConsumer target = targetFor(layer, solidBuilder, cutoutBuilder, translucentBuilder);
                                poseStack.pushPose();
                                poseStack.translate(x, y, z);
                                random.setSeed(state.getSeed(pos));
                                modelRenderer.tesselateBlock(view, model, state, pos, poseStack, target, true, random,
                                        state.getSeed(pos), OverlayTexture.NO_OVERLAY);
                                random.setSeed(state.getSeed(pos));
                                modelRenderer.tesselateBlock(view, model, state, pos, poseStack, outlineCapture, true, random,
                                        state.getSeed(pos), OverlayTexture.NO_OVERLAY);
                                poseStack.popPose();
                                blockCount[0]++;
                            }
                            FluidState fluidState = view.getFluidState(pos);
                            if (!fluidState.isEmpty()) {
                                RenderType fluidLayer = ItemBlockRenderTypes.getRenderLayer(fluidState);
                                float dx = pos.getX() - (pos.getX() & 15), dy = pos.getY() - (pos.getY() & 15),
                                        dz = pos.getZ() - (pos.getZ() & 15);
                                dispatcher.renderLiquid(pos, view, new SectionOffsetVertexConsumer(
                                        targetFor(fluidLayer, solidBuilder, cutoutBuilder, translucentBuilder), dx, dy, dz), state, fluidState);
                                dispatcher.renderLiquid(pos, view, new SectionOffsetVertexConsumer(outlineCapture, dx, dy, dz),
                                        state, fluidState);
                            }
                            BlockEntity blockEntity = view.getBlockEntity(pos);
                            if (blockEntity != null) blockEntities.add(blockEntity);
                        }
                    }
                }
            });
            return new Result(solidBuilder.build(), cutoutBuilder.build(), translucentBuilder.build(),
                    outlineCapture.finish(), blockEntities, blockCount[0]);
        } catch (RuntimeException exception) {
            close();
            throw exception;
        }
    }

    private static VertexConsumer targetFor(RenderType layer, VertexConsumer solid, VertexConsumer cutout, VertexConsumer translucent) {
        if (layer == RenderType.translucent()) return translucent;
        if (layer == RenderType.solid()) return solid;
        return cutout;
    }

    /** Adds a constant offset to every vertex position written through it; everything else passes through. */
    private record SectionOffsetVertexConsumer(VertexConsumer delegate, float dx, float dy, float dz)
            implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x + dx, y + dy, z + dz);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            delegate.setColor(red, green, blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }

    /**
     * Records position and uv (all the outline needs: it is filled with a flat colour when drawn) instead of writing
     * into a GPU buffer. addVertex starts a new vertex whose attributes arrive in the setXxx calls after it, so each
     * is committed once the next one starts or finish() runs.
     */
    private static final class OutlineCapture implements VertexConsumer {
        private final List<OutlineVertex> vertices = new ArrayList<>();
        private boolean hasPending;
        private float px, py, pz, pu, pv;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            flushPending();
            hasPending = true;
            px = x; py = y; pz = z; pu = 0; pv = 0;
            return this;
        }

        private void flushPending() {
            if (hasPending) vertices.add(new OutlineVertex(px, py, pz, pu, pv));
            hasPending = false;
        }

        List<OutlineVertex> finish() {
            flushPending();
            return vertices;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            pu = u; pv = v;
            return this;
        }

        @Override public VertexConsumer setColor(int red, int green, int blue, int alpha) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
