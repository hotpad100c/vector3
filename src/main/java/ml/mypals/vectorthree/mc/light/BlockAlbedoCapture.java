package ml.mypals.vectorthree.mc.light;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.core.light.Light;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.ColorTargetState;
import ml.mypals.vectorthree.mc.gpu.DepthStencilState;
import ml.mypals.vectorthree.mc.gpu.FilterMode;
import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.GpuSampler;
import ml.mypals.vectorthree.mc.gpu.IndexType;
import ml.mypals.vectorthree.mc.gpu.PrimitiveTopology;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.render.DrawType;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import ml.mypals.vectorthree.mc.shape.area.AreaShape;
import ml.mypals.vectorthree.mc.shape.area.AreaSuppression;
import ml.mypals.vectorthree.mc.render.ShapeDraws;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Opaque-block albedo meshes, independent of the active chunk renderer and shader pack. They are kept per 16-block
 * section and shared by every light that reaches the section; sections are built nearest first within a time budget
 * and rebuilt only when the blocks around them change.
 */
final class BlockAlbedoCapture {
    private static final int MAX_SECTIONS = 12000;
    private static final long BUILD_BUDGET_NANOS = 3_000_000L;
    private static final int KEEP_FRAMES = 300;
    private static final Map<Long, Cache> CACHES = new HashMap<>();
    private static RenderPipeline solidPipeline, cutoutPipeline;
    private static ClientLevel world;
    private static int frame;

    private BlockAlbedoCapture() {}

    static boolean prepare() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            clear();
            return false;
        }
        if (world != level) {
            clear();
            world = level;
        }
        frame++;
        Vec3 eye = minecraft.gameRenderer.getMainCamera().getPosition();
        Set<Long> wanted = new HashSet<>();
        for (Light light : LightRenderer.activeLights()) addSections(level, light, wanted);
        List<Long> order = new ArrayList<>(wanted);
        double ex = eye.x / 16.0 - 0.5, ey = eye.y / 16.0 - 0.5, ez = eye.z / 16.0 - 0.5;
        order.sort(Comparator.comparingDouble(key -> {
            double dx = BlockPos.getX(key) - ex, dy = BlockPos.getY(key) - ey, dz = BlockPos.getZ(key) - ez;
            return dx * dx + dy * dy + dz * dz;
        }));
        if (order.size() > MAX_SECTIONS) order = order.subList(0, MAX_SECTIONS);
        long start = System.nanoTime();
        boolean built = false;
        for (long key : order) {
            Cache cache = CACHES.get(key);
            if (cache == null) {
                if (!level.hasChunk(BlockPos.getX(key), BlockPos.getZ(key))) continue;
                cache = new Cache(BlockPos.getX(key), BlockPos.getY(key), BlockPos.getZ(key));
                CACHES.put(key, cache);
            }
            cache.usedFrame = frame;
            if (cache.dirty && (!built || System.nanoTime() - start < BUILD_BUDGET_NANOS)) {
                cache.build(level);
                cache.dirty = false;
                built = true;
            }
        }
        CACHES.values().removeIf(cache -> {
            if (frame - cache.usedFrame <= KEEP_FRAMES) return false;
            cache.close();
            return true;
        });
        return CACHES.values().stream().anyMatch(cache -> cache.usedFrame == frame && cache.hasGeometry())
                || !areas().isEmpty();
    }

    static void draw(RenderPass pass, Matrix4f view) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (Cache cache : CACHES.values()) if (cache.usedFrame == frame) cache.draw(pass, view, eye);
        for (AreaShape area : areas()) area.drawBlocks(pass, pipeline(false), pipeline(true), view, eye);
    }

    private static List<AreaShape> areas() {
        List<AreaShape> found = new ArrayList<>();
        for (String id : ShapeTrackRegistry.shapeIds()) {
            if (ShapeTrackRegistry.shape(id) instanceof AreaShape area && area.stampsLight()) found.add(area);
        }
        return found;
    }

    static void invalidateRegion(BlockPos min, BlockPos max) {
        for (Cache cache : CACHES.values()) {
            if (cache.sectionX >= (min.getX() >> 4) - 1 && cache.sectionX <= (max.getX() >> 4) + 1
                    && cache.sectionY >= (min.getY() >> 4) - 1 && cache.sectionY <= (max.getY() >> 4) + 1
                    && cache.sectionZ >= (min.getZ() >> 4) - 1 && cache.sectionZ <= (max.getZ() >> 4) + 1) cache.dirty = true;
        }
    }

    static void invalidate(BlockPos pos) {
        int sectionX = pos.getX() >> 4, sectionY = pos.getY() >> 4, sectionZ = pos.getZ() >> 4;
        int edgeX = edge(pos.getX() & 15), edgeY = edge(pos.getY() & 15), edgeZ = edge(pos.getZ() & 15);
        for (int x = 0; x <= 1; x++) {
            for (int y = 0; y <= 1; y++) {
                for (int z = 0; z <= 1; z++) {
                    Cache cache = CACHES.get(BlockPos.asLong(sectionX + x * edgeX, sectionY + y * edgeY, sectionZ + z * edgeZ));
                    if (cache != null) cache.dirty = true;
                }
            }
        }
    }

    private static int edge(int local) {
        return local == 0 ? -1 : local == 15 ? 1 : 0;
    }

    static void invalidateChunk(int chunkX, int chunkZ) {
        for (Cache cache : CACHES.values()) {
            if (Math.abs(cache.sectionX - chunkX) <= 1 && Math.abs(cache.sectionZ - chunkZ) <= 1) cache.dirty = true;
        }
    }

    static void clear() {
        for (Cache cache : CACHES.values()) cache.close();
        CACHES.clear();
        world = null;
    }

    private static void addSections(ClientLevel level, Light light, Set<Long> out) {
        Vec3 center = light.position();
        double ex = light.radius(), ey = ex, ez = ex;
        if (light.type() == Light.Type.AREA) {
            Vec3 axis = light.direction().normalize();
            center = center.add(axis.scale(light.areaReach() * 0.5));
            double halfFace = Math.max(light.areaWidth(), light.areaHeight()) * 0.5;
            ex += Math.abs(axis.x) * light.areaReach() * 0.5 + halfFace;
            ey += Math.abs(axis.y) * light.areaReach() * 0.5 + halfFace;
            ez += Math.abs(axis.z) * light.areaReach() * 0.5 + halfFace;
        }
        int minY = Math.max(level.getMinSection(), Math.floorDiv((int) Math.floor(center.y - ey), 16));
        int maxY = Math.min(level.getMaxSection() - 1, Math.floorDiv((int) Math.floor(center.y + ey), 16));
        int maxX = Math.floorDiv((int) Math.floor(center.x + ex), 16), maxZ = Math.floorDiv((int) Math.floor(center.z + ez), 16);
        for (int x = Math.floorDiv((int) Math.floor(center.x - ex), 16); x <= maxX; x++) {
            for (int z = Math.floorDiv((int) Math.floor(center.z - ez), 16); z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) out.add(BlockPos.asLong(x, y, z));
            }
        }
    }

    private static RenderPipeline pipeline(boolean cutout) {
        if (cutout ? cutoutPipeline != null : solidPipeline != null) return cutout ? cutoutPipeline : solidPipeline;
        RenderPipeline result = RenderPipeline.register(RenderPipeline.builder()
                .withLocation(Mod.id(cutout ? "pipeline/block_albedo_cutout" : "pipeline/block_albedo_solid"))
                .withVertexShader("core/block_albedo")
                .withFragmentShader("core/block_albedo")
                .withBindGroupLayout(BindGroupLayout.builder().withSampler("Sampler0").build())
                .withVertexFormat(DefaultVertexFormat.BLOCK)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
                .withDepthStencilState(DepthStencilState.DEFAULT)
                .withCull(true)
                .build());
        if (cutout) cutoutPipeline = result;
        else solidPipeline = result;
        return result;
    }

    private static final class Cache {
        final int sectionX, sectionY, sectionZ;
        final Mesh solid = new Mesh(), cutout = new Mesh();
        boolean dirty = true;
        int usedFrame;

        Cache(int sectionX, int sectionY, int sectionZ) {
            this.sectionX = sectionX;
            this.sectionY = sectionY;
            this.sectionZ = sectionZ;
        }

        boolean hasGeometry() { return !solid.empty() || !cutout.empty(); }

        void build(ClientLevel level) {
            ByteBufferBuilder solidBytes = new ByteBufferBuilder(2048), cutoutBytes = new ByteBufferBuilder(2048);
            BufferBuilder solidBuilder = new BufferBuilder(solidBytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            BufferBuilder cutoutBuilder = new BufferBuilder(cutoutBytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            try {
                BlockColors colors = Minecraft.getInstance().getBlockColors();
                BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
                RandomSource random = RandomSource.create();
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();
                PoseStack poseStack = new PoseStack();
                int minX = sectionX << 4, minY = sectionY << 4, minZ = sectionZ << 4;
                boolean suppressedHere = AreaSuppression.overlaps(minX, minY, minZ, minX + 15, minY + 15, minZ + 15);
                for (int x = minX; x < minX + 16; x++) {
                    for (int z = minZ; z < minZ + 16; z++) {
                        for (int y = minY; y < minY + 16; y++) {
                            pos.set(x, y, z);
                            BlockState state = level.getBlockState(pos);
                            if (state.isAir() || state.getRenderShape() != RenderShape.MODEL
                                    || suppressedHere && AreaSuppression.isSuppressed(pos)) continue;
                            RenderType layer = ItemBlockRenderTypes.getChunkRenderType(state);
                            if (layer == RenderType.translucent()) continue;
                            BufferBuilder out = layer == RenderType.solid() ? solidBuilder : cutoutBuilder;
                            BakedModel model = dispatcher.getBlockModel(state);
                            poseStack.pushPose();
                            poseStack.translate(x - minX, y - minY, z - minZ);
                            for (Direction direction : Direction.values()) {
                                neighbour.setWithOffset(pos, direction);
                                if (!Block.shouldRenderFace(state, level, pos, direction, neighbour)) continue;
                                random.setSeed(state.getSeed(pos));
                                emit(level, out, poseStack.last(), model.getQuads(state, direction, random), colors, state, pos);
                            }
                            random.setSeed(state.getSeed(pos));
                            emit(level, out, poseStack.last(), model.getQuads(state, null, random), colors, state, pos);
                            poseStack.popPose();
                        }
                    }
                }
                solid.upload(solidBuilder.build());
                cutout.upload(cutoutBuilder.build());
            } finally {
                solidBytes.close();
                cutoutBytes.close();
            }
        }

        private void emit(ClientLevel level, BufferBuilder out, PoseStack.Pose pose, List<BakedQuad> quads, BlockColors colors,
                          BlockState state, BlockPos pos) {
            for (BakedQuad quad : quads) {
                int tint = quad.isTinted() ? colors.getColor(state, level, pos, quad.getTintIndex()) : -1;
                out.putBulkData(pose, quad, (tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, 1f,
                        0xF000F0, OverlayTexture.NO_OVERLAY);
            }
        }

        void draw(RenderPass pass, Matrix4f view, Vec3 eye) {
            if (!hasGeometry()) return;
            float dx = (float) ((sectionX << 4) - eye.x), dy = (float) ((sectionY << 4) - eye.y), dz = (float) ((sectionZ << 4) - eye.z);
            solid.draw(pass, pipeline(false), view, dx, dy, dz);
            cutout.draw(pass, pipeline(true), view, dx, dy, dz);
        }

        void close() { solid.close(); cutout.close(); }
    }

    private static final class Mesh {
        GpuBuffer vertices, indexBuffer;
        int indices;

        boolean empty() { return vertices == null || indices == 0; }

        void upload(MeshData data) {
            close();
            if (data == null) return;
            try {
                indices = data.drawState().indexCount();
                vertices = Gpu.device().createBuffer(() -> "vector3_block_albedo",
                        GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, data.vertexBuffer());
                ByteBuffer index = ShapeDraws.sequentialIndices(VertexFormat.Mode.QUADS, data.drawState().vertexCount(), indices);
                try {
                    indexBuffer = Gpu.device().createBuffer(() -> "vector3_block_albedo_index", GpuBuffer.USAGE_INDEX, index);
                } finally {
                    MemoryUtil.memFree(index);
                }
            } finally {
                data.close();
            }
        }

        void draw(RenderPass pass, RenderPipeline pipeline, Matrix4f view, float dx, float dy, float dz) {
            if (empty()) return;
            pass.setPipeline(pipeline);
            pass.setUniform("ModelViewMat", view);
            pass.setUniform("ProjMat", RenderSystem.getProjectionMatrix());
            pass.setUniform("ModelOffset", dx, dy, dz);
            pass.bindTexture("Sampler0", DrawType.view(TextureAtlas.LOCATION_BLOCKS), GpuSampler.clamp(FilterMode.NEAREST));
            pass.setVertexBuffer(0, vertices.slice());
            pass.setIndexBuffer(indexBuffer, IndexType.INT);
            pass.drawIndexed(indices, 1, 0, 0, 0);
        }

        void close() {
            if (vertices != null) vertices.close();
            if (indexBuffer != null) indexBuffer.close();
            vertices = null;
            indexBuffer = null;
            indices = 0;
        }
    }
}
