package ml.mypals.vectorthree.mc.light;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mc.compat.IrisCompat;
import ml.mypals.vectorthree.mc.gpu.BindGroupLayout;
import ml.mypals.vectorthree.mc.gpu.ColorTargetState;
import ml.mypals.vectorthree.mc.gpu.DepthStencilState;
import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.mc.gpu.FilterMode;
import ml.mypals.vectorthree.mc.gpu.GpuFormat;
import ml.mypals.vectorthree.mc.gpu.GpuSampler;
import ml.mypals.vectorthree.mc.gpu.GpuTextureView;
import ml.mypals.vectorthree.mc.gpu.PrimitiveTopology;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.vectorthree.mc.render.DrawType;
import ml.mypals.vectorthree.mc.render.ShapeDraws;
import ml.mypals.vectorthree.mixin.minecraft.CompositeRenderTypeAccessor;
import ml.mypals.vectorthree.mixin.minecraft.CompositeStateAccessor;
import ml.mypals.vectorthree.mixin.minecraft.TextureStateShardAccessor;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Captures base texture and tint without lightmap, fog or shader-pack lighting. Whatever is drawn through the level's
 * buffer source while the level renders with its vertex layout is the entity one is copied into a buffer of its own,
 * and so are the blocks around the lights (see BlockAlbedoCapture); both are drawn flat into a target the lights read.
 */
public final class AlbedoCapture {
    private static final class Capture {
        final DrawType type;
        final ByteBufferBuilder bytes = new ByteBufferBuilder(4096);
        final BufferBuilder builder;

        Capture(DrawType type) {
            this.type = type;
            this.builder = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        }
    }

    private static final Map<RenderType, Optional<DrawType>> TYPES = new IdentityHashMap<>();
    private static final Map<DrawType, Capture> CAPTURES = new LinkedHashMap<>();
    private static RenderPipeline pipeline;
    private static RenderTarget target;
    private static final Matrix4f view = new Matrix4f();
    private static boolean collecting, ready;

    private AlbedoCapture() {}

    /** At the start of the level render, with the matrix that takes the world to the camera's view. */
    public static void begin(Matrix4f viewMatrix) {
        discardCaptures();
        collecting = LightRenderer.hasLights() && !IrisCompat.isRenderingShadowPass();
        ready = false;
        if (collecting) view.set(viewMatrix);
    }

    public static void end() {
        collecting = false;
    }

    /** The buffer a render type draws into: also copied to the albedo capture when it is a plain textured entity layer. */
    public static VertexConsumer wrap(RenderType type, VertexConsumer real) {
        if (!collecting) return real;
        DrawType albedo = albedoType(type);
        if (albedo == null) return real;
        Capture capture = CAPTURES.computeIfAbsent(albedo, Capture::new);
        return VertexMultiConsumer.create(real, capture.builder);
    }

    public static void render(RenderTarget main) {
        collecting = false;
        ready = false;
        Map<DrawType, Capture> frame = new LinkedHashMap<>(CAPTURES);
        CAPTURES.clear();
        Map<DrawType, MeshData> built = new LinkedHashMap<>();
        try {
            if (main.width <= 0 || main.height <= 0) return;
            boolean blocks = BlockAlbedoCapture.prepare();
            for (Map.Entry<DrawType, Capture> entry : frame.entrySet()) {
                MeshData mesh = entry.getValue().builder.build();
                if (mesh != null) built.put(entry.getKey(), mesh);
            }
            if (!blocks && built.isEmpty()) return;
            RenderTarget albedo = ensureTarget(main);
            Gpu.device().createCommandEncoder().clearColorAndDepthTextures(Gpu.color(albedo), 0, Gpu.depth(albedo), 1.0);
            try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(() -> "vector3_geometry_albedo",
                    Gpu.color(albedo), Optional.empty(), Gpu.depth(albedo), OptionalDouble.empty())) {
                if (blocks) BlockAlbedoCapture.draw(pass, view);
                for (Map.Entry<DrawType, MeshData> entry : built.entrySet()) ShapeDraws.draw(pass, entry.getKey(), entry.getValue(), view);
            }
            ready = true;
        } finally {
            built.values().forEach(MeshData::close);
            frame.values().forEach(capture -> capture.bytes.close());
        }
    }

    public static boolean ready() { return ready; }
    public static @Nullable GpuTextureView colorView() { return ready ? Gpu.color(target) : null; }
    public static @Nullable GpuTextureView depthView() { return ready ? Gpu.depth(target) : null; }
    public static void blockChanged(BlockPos pos) { BlockAlbedoCapture.invalidate(pos); }
    public static void chunkChanged(int x, int z) { BlockAlbedoCapture.invalidateChunk(x, z); }
    public static void regionChanged(BlockPos min, BlockPos max) { BlockAlbedoCapture.invalidateRegion(min, max); }

    public static void clear() {
        collecting = false;
        ready = false;
        discardCaptures();
        BlockAlbedoCapture.clear();
        if (target != null) {
            target.destroyBuffers();
            target = null;
        }
    }

    private static void discardCaptures() {
        CAPTURES.values().forEach(capture -> capture.bytes.close());
        CAPTURES.clear();
    }

    static RenderTarget ensureTarget(RenderTarget main) {
        if (target == null) target = Gpu.target("vector3_geometry_albedo", main.width, main.height, true, GpuFormat.RGBA8_UNORM);
        else if (target.width != main.width || target.height != main.height) target.resize(main.width, main.height, false);
        return target;
    }

    static Matrix4f view() { return view; }

    static void ready(boolean value) { ready = value; }

    private static @Nullable DrawType albedoType(RenderType original) {
        Optional<DrawType> cached = TYPES.get(original);
        if (cached != null) return cached.orElse(null);
        ResourceLocation texture = texture(original);
        DrawType type = texture == null || !original.format().equals(DefaultVertexFormat.NEW_ENTITY)
                || original.mode() != VertexFormat.Mode.QUADS ? null
                : DrawType.textured("vector3_albedo", pipeline(), "Sampler0", texture, GpuSampler.clamp(FilterMode.NEAREST));
        TYPES.put(original, Optional.ofNullable(type));
        return type;
    }

    private static @Nullable ResourceLocation texture(RenderType type) {
        if (!(type instanceof CompositeRenderTypeAccessor composite)) return null;
        RenderStateShard.EmptyTextureStateShard texture = ((CompositeStateAccessor) (Object) composite.vector3$state()).vector3$textureState();
        return texture instanceof TextureStateShardAccessor accessor ? accessor.vector3$texture().orElse(null) : null;
    }

    private static RenderPipeline pipeline() {
        if (pipeline == null) {
            pipeline = RenderPipeline.register(RenderPipeline.builder()
                    .withLocation(Mod.id("pipeline/entity_albedo"))
                    .withVertexShader("core/entity_albedo")
                    .withFragmentShader("core/entity_albedo")
                    .withBindGroupLayout(BindGroupLayout.builder().withSampler("Sampler0").build())
                    .withVertexFormat(DefaultVertexFormat.NEW_ENTITY)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
                    .withDepthStencilState(DepthStencilState.DEFAULT)
                    .withCull(false)
                    .build());
        }
        return pipeline;
    }
}
