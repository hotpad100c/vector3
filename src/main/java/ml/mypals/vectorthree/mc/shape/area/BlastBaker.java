package ml.mypals.vectorthree.mc.shape.area;

import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.client.renderer.v1.render.AltModelBlockRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

final class BlastBaker {
    static final int MAX_BLOCKS = 32768;

    static final class Layer {
        final FloatArrayList data = new FloatArrayList();
        final IntArrayList colors = new IntArrayList();
        final IntArrayList lights = new IntArrayList();
        final IntArrayList occluders = new IntArrayList();

        int vertexCount() {
            return colors.size();
        }

        int quadCount() {
            return colors.size() / 4;
        }
    }

    record Piece(BlockPos pos, BlockState state, BlockEntity blockEntity, Layer solid, Layer cutout, Layer translucent) {
        Layer layer(int index) {
            return index == 0 ? solid : index == 1 ? cutout : translucent;
        }
    }

    record Result(List<Piece> pieces, boolean truncated) {}

    private final AltModelBlockRenderer modelRenderer;
    private final FluidRenderer fluidRenderer;

    BlastBaker() {
        Minecraft minecraft = Minecraft.getInstance();
        this.modelRenderer = Renderer.get().altModelBlockRenderer(true, true, minecraft.getBlockColors());
        this.fluidRenderer = new FluidRenderer(minecraft.getModelManager().getFluidStateModelSet());
    }

    /** Null when {@code stale} turns true before it finishes. */
    Result bake(BlockAndTintGetter level, BlockPos min, BlockPos max, BooleanSupplier stale) {
        List<Piece> pieces = new ArrayList<>();
        boolean[] truncated = {false};
        boolean[] abandoned = {false};
        AreaBakeView region = new AreaBakeView(level, min, max);
        IsolatedView view = new IsolatedView(region);
        AreaSuppression.bypassing(() -> {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = min.getX(); x <= max.getX(); x++) {
                if (stale.getAsBoolean()) {
                    abandoned[0] = true;
                    return;
                }
                for (int y = min.getY(); y <= max.getY(); y++) {
                    for (int z = min.getZ(); z <= max.getZ(); z++) {
                        pos.set(x, y, z);
                        BlockState state = region.getBlockState(pos);
                        FluidState fluid = region.getFluidState(pos);
                        if (state.isAir() && fluid.isEmpty()) continue;
                        if (pieces.size() >= MAX_BLOCKS) {
                            truncated[0] = true;
                            return;
                        }
                        BlockPos at = pos.immutable();
                        view.current = at;
                        Output output = new Output(at);
                        if (!state.isAir()) {
                            var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
                            QuadEmitter emitter = Renderer.get().quadEmitter(quad ->
                                    quad.buffer(OverlayTexture.NO_OVERLAY, output.blocks[Output.index(quad.chunkLayer())]));
                            modelRenderer.tesselateBlock(emitter, 0, 0, 0, view, at, state, new ConnectedModel(model, region), at.asLong());
                            output.finish();
                        }
                        if (!fluid.isEmpty()) {
                            fluidRenderer.tesselate(view, at, output, state, fluid);
                            output.finish();
                        }
                        BlockEntity blockEntity = region.getBlockEntity(at);
                        if (blockEntity != null
                                || output.solid.vertexCount() + output.cutout.vertexCount() + output.translucent.vertexCount() > 0) {
                            pieces.add(new Piece(at, state, blockEntity, output.solid, output.cutout, output.translucent));
                        }
                    }
                }
            }
        });
        if (abandoned[0]) return null;
        findOccluders(pieces);
        return new Result(pieces, truncated[0]);
    }

    private static void findOccluders(List<Piece> pieces) {
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap index = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        index.defaultReturnValue(-1);
        for (int i = 0; i < pieces.size(); i++) index.put(pieces.get(i).pos().asLong(), i);
        for (Piece piece : pieces) {
            for (int layer = 0; layer < 3; layer++) {
                Layer data = piece.layer(layer);
                for (int quad = 0; quad < data.quadCount(); quad++) {
                    Direction face = boundaryFace(data, quad);
                    int neighbor = face == null ? -1 : index.get(piece.pos().relative(face).asLong());
                    boolean hidden = neighbor >= 0
                            && !net.minecraft.world.level.block.Block.shouldRenderFace(piece.state(), pieces.get(neighbor).state(), face);
                    data.occluders.add(hidden ? neighbor : -1);
                }
            }
        }
    }

    private static Direction boundaryFace(Layer layer, int quad) {
        float[] data = layer.data.elements();
        int first = quad * 4 * 8;
        for (Direction direction : Direction.values()) {
            int axis = direction.getAxis().ordinal();
            float plane = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
            boolean flat = true;
            for (int v = 0; v < 4 && flat; v++) flat = Math.abs(data[first + v * 8 + axis] - plane) < 1.0e-4f;
            if (!flat) continue;
            float normal = data[first + 5 + axis];
            if (Math.abs(normal) > 0.5f && Math.signum(normal) != direction.getAxisDirection().getStep()) continue;
            return direction;
        }
        return null;
    }

    private static final class Output implements FluidRenderer.Output {
        final Layer solid = new Layer(), cutout = new Layer(), translucent = new Layer();
        private final Recorder[] blocks;
        private final Recorder[] fluids;

        // FluidRenderer writes section-local positions; its recorders make them block-local.
        Output(BlockPos pos) {
            blocks = new Recorder[]{new Recorder(solid, 0, 0, 0), new Recorder(cutout, 0, 0, 0), new Recorder(translucent, 0, 0, 0)};
            float dx = -(pos.getX() & 15), dy = -(pos.getY() & 15), dz = -(pos.getZ() & 15);
            fluids = new Recorder[]{new Recorder(solid, dx, dy, dz), new Recorder(cutout, dx, dy, dz), new Recorder(translucent, dx, dy, dz)};
        }

        private static int index(ChunkSectionLayer layer) {
            return layer == ChunkSectionLayer.TRANSLUCENT ? 2 : layer == ChunkSectionLayer.CUTOUT ? 1 : 0;
        }

        @Override
        public VertexConsumer getBuilder(ChunkSectionLayer layer) {
            return fluids[index(layer)];
        }

        void finish() {
            for (Recorder recorder : blocks) recorder.finish();
            for (Recorder recorder : fluids) recorder.finish();
        }
    }

    private static final class Recorder implements VertexConsumer {
        private final Layer layer;
        private final float dx, dy, dz;
        private boolean pending;
        private float x, y, z, u, v, nx, ny = 1, nz;
        private int color = -1, light;

        Recorder(Layer layer, float dx, float dy, float dz) {
            this.layer = layer;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
        }

        private void flush() {
            if (!pending) return;
            layer.data.add(x);
            layer.data.add(y);
            layer.data.add(z);
            layer.data.add(u);
            layer.data.add(v);
            layer.data.add(nx);
            layer.data.add(ny);
            layer.data.add(nz);
            layer.colors.add(color);
            layer.lights.add(light);
            pending = false;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            flush();
            pending = true;
            this.x = x + dx;
            this.y = y + dy;
            this.z = z + dz;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            color = alpha << 24 | red << 16 | green << 8 | blue;
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            color = argb;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.u = u;
            this.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            light = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            nx = x;
            ny = y;
            nz = z;
            return this;
        }

        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv3(float u, float v) { return this; }
        @Override public VertexConsumer setLineWidth(float width) { return this; }

        void finish() {
            flush();
        }
    }

    // Faces open at rest connect to the region like terrain; those a neighbour hides come from the block on its own,
    // since a connected model leaves them out and the blast uncovers them.
    private static final class ConnectedModel extends WrapperBlockStateModel {
        private final AreaBakeView region;

        ConnectedModel(BlockStateModel model, AreaBakeView region) {
            super(model);
            this.region = region;
        }

        @Override
        public void emitQuads(QuadEmitter emitter, BlockAndTintGetter isolated, BlockPos pos, BlockState state,
                              RandomSource random, Predicate<Direction> cullTest) {
            boolean[] hidden = new boolean[6];
            boolean anyHidden = false;
            for (Direction face : Direction.values()) {
                hidden[face.ordinal()] = !Block.shouldRenderFace(state, region.getBlockState(pos.relative(face)), face);
                anyHidden |= hidden[face.ordinal()];
            }
            emitter.pushTransform(quad -> !onHiddenFace(quad, hidden));
            super.emitQuads(emitter, region, pos, state, random, face -> face != null && hidden[face.ordinal()]);
            emitter.popTransform();
            if (!anyHidden) return;
            random.setSeed(pos.asLong());
            emitter.pushTransform(quad -> onHiddenFace(quad, hidden));
            super.emitQuads(emitter, isolated, pos, state, random, face -> face != null && !hidden[face.ordinal()]);
            emitter.popTransform();
        }

        private static boolean onHiddenFace(QuadView quad, boolean[] hidden) {
            Direction face = quad.lightFace();
            if (!hidden[face.ordinal()]) return false;
            int axis = face.getAxis().ordinal();
            float plane = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
            for (int v = 0; v < 4; v++) if (Math.abs(quad.posByIndex(v, axis) - plane) >= 1.0e-4f) return false;
            return true;
        }
    }

    private static final class IsolatedView implements BlockAndTintGetter {
        private final AreaBakeView region;
        BlockPos current = BlockPos.ZERO;

        IsolatedView(AreaBakeView region) {
            this.region = region;
        }

        @Override
        public @NonNull BlockState getBlockState(@NonNull BlockPos pos) {
            return pos.equals(current) ? region.getBlockState(pos) : Blocks.AIR.defaultBlockState();
        }

        @Override
        public @NonNull FluidState getFluidState(@NonNull BlockPos pos) {
            return pos.equals(current) ? region.getFluidState(pos) : Fluids.EMPTY.defaultFluidState();
        }

        @Override
        public BlockEntity getBlockEntity(@NonNull BlockPos pos) {
            return null;
        }

        @Override
        public int getBrightness(@NonNull LightLayer layer, @NonNull BlockPos pos) {
            if (pos.equals(current) || region.getBlockState(pos).isAir()) return region.getBrightness(layer, pos);
            if (layer == LightLayer.SKY) return 15;
            int best = 0;
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (region.getBlockState(next).isAir()) best = Math.max(best, region.getBrightness(LightLayer.BLOCK, next));
            }
            return best;
        }

        @Override
        public int getRawBrightness(@NonNull BlockPos pos, int skyDarken) {
            return Math.max(getBrightness(LightLayer.SKY, pos) - skyDarken, getBrightness(LightLayer.BLOCK, pos));
        }

        @Override
        public boolean canSeeSky(@NonNull BlockPos pos) {
            return getBrightness(LightLayer.SKY, pos) >= 15;
        }

        @Override public @NonNull LevelLightEngine getLightEngine() { return region.getLightEngine(); }
        @Override public int getHeight() { return region.getHeight(); }
        @Override public int getMinY() { return region.getMinY(); }
        @Override public @NonNull CardinalLighting cardinalLighting() { return region.cardinalLighting(); }
        @Override public int getBlockTint(@NonNull BlockPos pos, @NonNull ColorResolver resolver) { return region.getBlockTint(pos, resolver); }
    }
}
