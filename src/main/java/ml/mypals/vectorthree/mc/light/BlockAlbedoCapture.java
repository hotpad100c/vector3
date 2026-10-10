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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Local opaque-block albedo meshes, independent of the active chunk renderer and shader pack. */
final class BlockAlbedoCapture {
    private static final int GRID = 4;
    private static final int MAX_CELLS = 32768;
    private static final int MAX_LIGHTS = 4;
    private static final Map<Key, Cache> CACHES = new LinkedHashMap<>();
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
        List<Light> lights = new ArrayList<>(LightRenderer.activeLights());
        lights.sort(Comparator.comparingDouble(light -> light.position().distanceToSqr(eye)));
        Set<Key> wanted = new HashSet<>();
        int newBuilds = 0;
        for (int i = 0; i < Math.min(MAX_LIGHTS, lights.size()); i++) {
            Key key = bounds(level, lights.get(i));
            if (key == null) continue;
            wanted.add(key);
            Cache cache = CACHES.computeIfAbsent(key, Cache::new);
            if ((cache.dirty || frame - cache.builtFrame > 120) && newBuilds < 1) {
                cache.build();
                cache.builtFrame = frame;
                cache.dirty = false;
                newBuilds++;
            }
        }
        CACHES.entrySet().removeIf(entry -> {
            if (wanted.contains(entry.getKey())) return false;
            entry.getValue().close();
            return true;
        });
        return CACHES.values().stream().anyMatch(Cache::hasGeometry);
    }

    static void draw(RenderPass pass, Matrix4f view) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (Cache cache : CACHES.values()) cache.draw(pass, view, eye);
    }

    static void invalidate(BlockPos pos) {
        for (Cache cache : CACHES.values()) {
            Key key = cache.key;
            if (pos.getX() >= key.minX && pos.getX() <= key.maxX
                    && pos.getY() >= key.minY && pos.getY() <= key.maxY
                    && pos.getZ() >= key.minZ && pos.getZ() <= key.maxZ) cache.dirty = true;
        }
    }

    static void invalidateChunk(int chunkX, int chunkZ) {
        int minX = chunkX << 4, minZ = chunkZ << 4;
        for (Cache cache : CACHES.values()) {
            Key key = cache.key;
            if (key.minX <= minX + 15 && key.maxX >= minX
                    && key.minZ <= minZ + 15 && key.maxZ >= minZ) cache.dirty = true;
        }
    }

    static void clear() {
        for (Cache cache : CACHES.values()) cache.close();
        CACHES.clear();
        world = null;
    }

    private static Key bounds(ClientLevel level, Light light) {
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
        int x = Math.floorDiv((int) Math.floor(center.x), GRID) * GRID;
        int y = Math.floorDiv((int) Math.floor(center.y), GRID) * GRID;
        int z = Math.floorDiv((int) Math.floor(center.z), GRID) * GRID;
        int hx = (int) Math.ceil(ex) + GRID, hy = (int) Math.ceil(ey) + GRID, hz = (int) Math.ceil(ez) + GRID;
        // A light too long for the budget keeps the part around it, where the albedo matters most.
        while ((long) (hx * 2 + 1) * (hy * 2 + 1) * (hz * 2 + 1) > MAX_CELLS) {
            hx = Math.max(GRID, hx * 9 / 10);
            hy = Math.max(GRID, hy * 9 / 10);
            hz = Math.max(GRID, hz * 9 / 10);
        }
        return new Key(level, x - hx, y - hy, z - hz, x + hx, y + hy, z + hz);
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

    private record Key(ClientLevel level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {}

    private static final class Cache {
        final Key key;
        final Mesh solid = new Mesh(), cutout = new Mesh();
        boolean dirty = true;
        int builtFrame;

        Cache(Key key) { this.key = key; }

        boolean hasGeometry() { return !solid.empty() || !cutout.empty(); }

        void build() {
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
                for (int x = key.minX; x <= key.maxX; x++) {
                    for (int z = key.minZ; z <= key.maxZ; z++) {
                        if (!key.level.hasChunk(x >> 4, z >> 4)) continue;
                        for (int y = key.minY; y <= key.maxY; y++) {
                            pos.set(x, y, z);
                            BlockState state = key.level.getBlockState(pos);
                            if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) continue;
                            RenderType layer = ItemBlockRenderTypes.getChunkRenderType(state);
                            if (layer == RenderType.translucent()) continue;
                            BufferBuilder out = layer == RenderType.solid() ? solidBuilder : cutoutBuilder;
                            BakedModel model = dispatcher.getBlockModel(state);
                            poseStack.pushPose();
                            poseStack.translate(x - key.minX, y - key.minY, z - key.minZ);
                            for (Direction direction : Direction.values()) {
                                neighbour.setWithOffset(pos, direction);
                                if (!Block.shouldRenderFace(state, key.level, pos, direction, neighbour)) continue;
                                random.setSeed(state.getSeed(pos));
                                emit(out, poseStack.last(), model.getQuads(state, direction, random), colors, state, pos);
                            }
                            random.setSeed(state.getSeed(pos));
                            emit(out, poseStack.last(), model.getQuads(state, null, random), colors, state, pos);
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

        private void emit(BufferBuilder out, PoseStack.Pose pose, List<BakedQuad> quads, BlockColors colors, BlockState state,
                          BlockPos pos) {
            for (BakedQuad quad : quads) {
                int tint = quad.isTinted() ? colors.getColor(state, key.level, pos, quad.getTintIndex()) : -1;
                out.putBulkData(pose, quad, (tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, 1f,
                        0xF000F0, OverlayTexture.NO_OVERLAY);
            }
        }

        void draw(RenderPass pass, Matrix4f view, Vec3 eye) {
            if (!hasGeometry()) return;
            float dx = (float) (key.minX - eye.x), dy = (float) (key.minY - eye.y), dz = (float) (key.minZ - eye.z);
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
