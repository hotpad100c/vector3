package ml.mypals.vectorthree.mc.shape.model;

import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.core.Mod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.vectorthree.mc.gpu.GpuBuffer;
import ml.mypals.vectorthree.mc.gpu.GpuBufferSlice;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.gpu.BlendFunction;
import ml.mypals.vectorthree.mc.gpu.ColorTargetState;
import ml.mypals.vectorthree.mc.gpu.CompareOp;
import ml.mypals.vectorthree.mc.gpu.DepthStencilState;
import ml.mypals.vectorthree.mc.gpu.IndexType;
import ml.mypals.vectorthree.mc.gpu.PrimitiveTopology;
import ml.mypals.vectorthree.mc.gpu.RenderPipeline;
import ml.mypals.ryansrenderingkit.builders.vertexBuilders.VertexBuilder;
import ml.mypals.ryansrenderingkit.shape.Shape;
import ml.mypals.ryansrenderingkit.shape.basics.tags.EmptyMesh;
import ml.mypals.ryansrenderingkit.shape.model.ObjModelShape;
import ml.mypals.ryansrenderingkit.transform.shapeTransformers.DefaultTransformer;
import ml.mypals.vectorthree.core.pose.EntityPose;
import ml.mypals.vectorthree.core.pose.PartTree;
import ml.mypals.vectorthree.mc.camera.PreviewPass;
import ml.mypals.vectorthree.mc.compat.IrisCompat;
import ml.mypals.vectorthree.mc.pose.EntityPoses;
import ml.mypals.vectorthree.mc.shape.entity.ShapeEntities;
import ml.mypals.vectorthree.mc.render.IrisBypassTarget;
import ml.mypals.vectorthree.mc.render.DrawType;
import com.mojang.blaze3d.vertex.VertexFormat;
import ml.mypals.vectorthree.mc.render.ScreenLayer;
import ml.mypals.vectorthree.core.shape.ShapeState;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import ml.mypals.vectorthree.core.shape.media.ImageDecoder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.awt.Color;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.OptionalDouble;

/**
 * An OBJ model kept on the GPU (see {@link ObjModel} for parsing): uploaded once, and each frame only a transform
 * and colour per material are written. Solid colour, one chosen texture, or the model's own MTL materials.
 * <p>
 * RRK still owns the shape (manager, hierarchy, picking), but its per-frame vertex path is skipped: the mesh is
 * prepared in LevelRenderer#submitFeatures and drawn inside the main pass, like AreaShape (see AreaMainPassMixin).
 * With a shader pack it either bypasses Iris like ImageShape (the shape's "bypass shaders" option), or goes through
 * Iris's entity program with an entity-format copy of the mesh.
 */
public final class TexturedObjShape extends ObjModelShape implements EmptyMesh {
    public static final String MODE = "vector3:obj_mode";
    public static final String TEXTURE = "vector3:obj_texture";
    public static final String LIGHTING = "vector3:obj_lighting";
    /** Pivot overrides for posing: {@code part=x,y,z;part=x,y,z}. */
    public static final String PIVOTS = "vector3:obj_pivots";
    private static final String DEFAULT_MODEL = "ryansrenderingkit:models/monkey.obj";
    private static final ResourceLocation WHITE = Mod.id("obj/white");
    private record TextureKey(ObjModel.TextureRef texture, @Nullable ObjModel.TextureRef normal,
            @Nullable ObjModel.TextureRef specular) {}

    private static final Map<TextureKey, ResourceLocation> TEXTURES = new HashMap<>();
    private static boolean whiteLoaded;

    public enum Mode {
        SOLID("solid"), TEXTURE("texture"), MATERIALS("mtl");

        public final String id;

        Mode(String id) {
            this.id = id;
        }

        public static Mode of(@Nullable String id) {
            for (Mode mode : values()) if (mode.id.equals(id)) return mode;
            return SOLID;
        }
    }

    private record FrameDraw(DrawType type, Matrix4f modelView, Vector4f color, Matrix4f textureMat, int first, int count,
            boolean translucent) {}

    private final Mode mode;
    private final @Nullable String texturePath;
    private final boolean lighting;
    private final String shapeId;
    private Map<String, Vector3f> pivots;
    private ObjModel model;
    private GpuBuffer gpuVertices;
    private GpuBuffer gpuIndices;
    private boolean failed;
    private final List<FrameDraw> frameDraws = new ArrayList<>();

    public static Mode mode(ShapeState state) {
        return Mode.of(state.blockProperties() == null ? null : state.blockProperties().get(MODE));
    }

    public static @Nullable String texturePath(ShapeState state) {
        return state.blockProperties() == null ? null : state.blockProperties().get(TEXTURE);
    }

    public static boolean lighting(ShapeState state) {
        return state.blockProperties() != null && "true".equals(state.blockProperties().get(LIGHTING));
    }

    public static Map<String, Vector3f> pivots(@Nullable Map<String, String> properties) {
        Map<String, Vector3f> result = new LinkedHashMap<>();
        String text = properties == null ? null : properties.get(PIVOTS);
        if (text == null) return result;
        for (String entry : text.split(";")) {
            int equals = entry.lastIndexOf('=');
            String[] xyz = equals < 0 ? new String[0] : entry.substring(equals + 1).split(",");
            if (xyz.length != 3) continue;
            try {
                result.put(entry.substring(0, equals), new Vector3f(Float.parseFloat(xyz[0]), Float.parseFloat(xyz[1]),
                        Float.parseFloat(xyz[2])));
            } catch (NumberFormatException ignored) {
                // A malformed entry only loses that pivot.
            }
        }
        return result;
    }

    public static String encodePivots(Map<String, Vector3f> pivots) {
        StringBuilder text = new StringBuilder();
        pivots.forEach((name, pivot) -> text.append(text.isEmpty() ? "" : ";").append(name).append('=')
                .append(pivot.x).append(',').append(pivot.y).append(',').append(pivot.z));
        return text.toString();
    }

    public void setPivots(Map<String, Vector3f> pivots) {
        this.pivots = pivots;
    }

    public List<String> partNames() {
        return model.parts.stream().map(ObjModel.Part::name).toList();
    }

    public PartTree partTree() {
        PartTree.Builder builder = PartTree.builder();
        for (ObjModel.Part part : model.parts) builder.add(part.name(), part.parent());
        return builder.build();
    }

    /** The part's pivot: the override if there is one, else the centre of its faces. */
    public Vector3f pivotOf(String part) {
        Vector3f override = pivots.get(part);
        if (override != null) return new Vector3f(override);
        for (ObjModel.Part candidate : model.parts) if (candidate.name().equals(part)) return new Vector3f(candidate.center());
        return new Vector3f();
    }

    public TexturedObjShape(String shapeId, @Nullable Map<String, String> properties, String modelPath, Mode mode,
            @Nullable String texturePath, boolean lighting, Color color, boolean seeThrough) {
        super(Shape.RenderingType.BATCH, color, seeThrough);
        this.transformer = new DefaultTransformer(this, Vec3.ZERO);
        this.transformFunction = transformer -> {};
        this.mode = mode;
        this.texturePath = texturePath;
        this.lighting = lighting;
        this.shapeId = shapeId;
        this.pivots = pivots(properties);
        String source = modelPath == null || modelPath.isBlank() ? DEFAULT_MODEL : modelPath;
        try {
            model = ObjModel.load(source);
        } catch (Exception exception) {
            failed = true;
            model = new ObjModel();
            Mod.LOGGER.warn("Could not load OBJ {}", source, exception);
        }
        // Picking, bounds and wireframes use RRK's position/index view of the same triangles.
        modelVertexes = List.copyOf(model.positions);
        indexBuffer = new int[model.corners.size()];
        for (int i = 0; i < indexBuffer.length; i++) indexBuffer[i] = model.corners.get(i).position();
        if (!failed && !model.corners.isEmpty()) upload();
        syncLastToTarget();
    }

    private void upload() {
        Map<ObjModel.Corner, Integer> unique = new HashMap<>();
        List<ObjModel.Corner> vertices = new ArrayList<>();
        int[] indices = new int[model.corners.size()];
        for (int i = 0; i < indices.length; i++) {
            indices[i] = unique.computeIfAbsent(model.corners.get(i), corner -> {
                vertices.add(corner);
                return vertices.size() - 1;
            });
        }
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(Math.max(256, vertices.size() * 24))) {
            BufferBuilder builder = new BufferBuilder(bytes, VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (ObjModel.Corner corner : vertices) {
                Vec3 p = model.positions.get(corner.position());
                float[] uv = model.uv(corner);
                builder.addVertex((float) p.x, (float) p.y, (float) p.z).setUv(uv[0], uv[1]).setColor(0xFFFFFFFF);
            }
            MeshData mesh = builder.build();
            if (mesh == null) return;
            try {
                gpuVertices = Gpu.device().createBuffer(() -> "vector3_obj/vertex", GpuBuffer.USAGE_VERTEX,
                        mesh.vertexBuffer());
            } finally {
                mesh.close();
            }
        }
        ByteBuffer indexBytes = MemoryUtil.memAlloc(indices.length * Integer.BYTES);
        try {
            indexBytes.asIntBuffer().put(indices);
            gpuIndices = Gpu.device().createBuffer(() -> "vector3_obj/index", GpuBuffer.USAGE_INDEX, indexBytes);
        } finally {
            MemoryUtil.memFree(indexBytes);
        }
    }

    @Override protected void generateRawGeometry(boolean regenerate) {}

    @Override
    protected void drawInternal(VertexBuilder builder) {
        if (failed || gpuVertices == null || !enabled() || baseColor.getAlpha() == 0) return;
        boolean screen = ScreenLayer.isRendering();
        try {
            frameDraws.clear();
            prepareDraws(screen ? ScreenLayer.basePose() : new Matrix4f(RenderSystem.getModelViewMatrix()), !screen);
            draw(false);
            draw(true);
        } catch (Exception exception) {
            failed = true;
            Mod.LOGGER.warn("OBJ draw failed, pausing it until the shape is rebuilt", exception);
        } finally {
            frameDraws.clear();
        }
    }

    private void prepareDraws(Matrix4f base, boolean publishFrames) {
        PoseStack poseStack = new PoseStack();
        beforeDraw(poseStack, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), true);
        Matrix4f pose = new Matrix4f(poseStack.last().pose());
        Matrix4f[] world = partMatrices(pose, publishFrames);
        ObjModel.Material chosen = mode == Mode.TEXTURE ? chosenMaterial() : ObjModel.Material.DEFAULT;
        if (world == null && mode != Mode.MATERIALS) {
            addDraw(new Matrix4f(base).mul(pose), pose, chosen, 0, model.corners.size());
            return;
        }
        for (ObjModel.Range range : model.ranges) {
            Matrix4f partPose = world == null ? pose : new Matrix4f(pose).mul(world[range.part()]);
            addDraw(new Matrix4f(base).mul(partPose), partPose, mode == Mode.MATERIALS ? range.material() : chosen,
                    range.first(), range.count());
        }
    }

    // Each part's matrix in model space, or null when nothing poses the shape. A part turns about its pivot (plus
    // its offset) inside its parent's frame; the poses stack in track order like an entity's.
    private @Nullable Matrix4f[] partMatrices(Matrix4f pose, boolean publishFrames) {
        UUID uuid = ShapeEntities.uuidOf(shapeId);
        List<EntityPose> poses = EntityPoses.get(uuid);
        boolean watched = publishFrames && EntityPoses.isWatched(uuid) && !PreviewPass.isRendering()
                && !IrisCompat.isRenderingShadowPass();
        if (poses.isEmpty() && !watched) return null;
        int count = model.parts.size();
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < count; i++) index.put(model.parts.get(i).name(), i);
        float[][] rotation = new float[count][3], offset = new float[count][3];
        for (EntityPose entityPose : poses) {
            boolean absolute = entityPose.mode() == EntityPose.Mode.ABSOLUTE;
            for (Map.Entry<String, EntityPose.Limb> entry : entityPose.parts().entrySet()) {
                Integer at = index.get(entry.getKey());
                if (at == null) continue;
                EntityPose.Limb limb = entry.getValue();
                if (limb.rotate()) {
                    float[] target = {limb.xRot(), limb.yRot(), limb.zRot()};
                    for (int k = 0; k < 3; k++) rotation[at][k] = absolute ? target[k] : rotation[at][k] + target[k];
                }
                if (limb.move()) {
                    float[] target = {limb.x(), limb.y(), limb.z()};
                    for (int k = 0; k < 3; k++) offset[at][k] = absolute ? target[k] : offset[at][k] + target[k];
                }
            }
        }
        Matrix4f[] world = new Matrix4f[count];
        Map<String, EntityPoses.Frame> frames = watched ? new LinkedHashMap<>() : null;
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        boolean[] visiting = new boolean[count];
        for (int i = 0; i < count; i++) world(i, world, visiting, rotation, offset, pose, frames, camera);
        if (watched) EntityPoses.publishFrames(uuid, frames);
        return world;
    }

    private Matrix4f world(int i, Matrix4f[] world, boolean[] visiting, float[][] rotation, float[][] offset,
            Matrix4f pose, @Nullable Map<String, EntityPoses.Frame> frames, Vec3 camera) {
        if (world[i] != null) return world[i];
        ObjModel.Part part = model.parts.get(i);
        int parentIndex = part.parent();
        visiting[i] = true;
        Matrix4f parent = parentIndex < 0 || visiting[parentIndex] ? new Matrix4f()
                : world(parentIndex, world, visiting, rotation, offset, pose, frames, camera);
        visiting[i] = false;
        Vector3f pivot = pivotOf(part.name());
        float x = rotation[i][0] * Mth.DEG_TO_RAD, y = rotation[i][1] * Mth.DEG_TO_RAD, z = rotation[i][2] * Mth.DEG_TO_RAD;
        world[i] = new Matrix4f(parent).translate(pivot.x + offset[i][0], pivot.y + offset[i][1], pivot.z + offset[i][2])
                .rotateZYX(z, y, x).translate(-pivot.x, -pivot.y, -pivot.z);
        if (frames != null) {
            frames.put(part.name(), EntityPoses.frame(new Matrix4f(pose).mul(parent),
                    new Vector3f(pivot.x + offset[i][0], pivot.y + offset[i][1], pivot.z + offset[i][2]),
                    rotation[i], offset[i], camera));
        }
        return world[i];
    }

    // core/obj_lit reads the shape's own transform from TextureMat to light faces in world orientation. It is never
    // used while a shader pack is loaded, even when the shape bypasses it: the pack does the lighting then.
    private void addDraw(Matrix4f modelView, Matrix4f pose, ObjModel.Material material, int first, int count) {
        float inverse = 1f / 255f;
        Vector4f color = new Vector4f(baseColor.getRed() * inverse * material.red(),
                baseColor.getGreen() * inverse * material.green(), baseColor.getBlue() * inverse * material.blue(),
                baseColor.getAlpha() * inverse * material.alpha());
        if (color.w <= 0) return;
        boolean lit = lighting && !IrisCompat.isPackInUse();
        DrawType type = ShapeTrackRegistry.objType(texture(material), seeThrough, lit);
        frameDraws.add(new FrameDraw(type, modelView, color, lit ? pose : new Matrix4f(), first, count,
                seeThrough || color.w < 1));
    }

    private void draw(boolean translucent) {
        if (frameDraws.stream().noneMatch(draw -> draw.translucent() == translucent)) return;
        var target = IrisBypassTarget.targetFor(Minecraft.getInstance().getMainRenderTarget(), "Obj");
        try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(() -> "vector3_obj",
                Gpu.color(target), Optional.empty(), Gpu.depth(target), OptionalDouble.empty())) {
            for (FrameDraw draw : frameDraws) {
                if (draw.translucent() != translucent) continue;
                pass.setPipeline(draw.type().pipeline());
                pass.setUniform("ModelViewMat", draw.modelView());
                pass.setUniform("ProjMat", RenderSystem.getProjectionMatrix());
                pass.setUniform("TextureMat", draw.textureMat());
                pass.setUniform("ColorModulator", draw.color().x, draw.color().y, draw.color().z, draw.color().w);
                for (DrawType.Texture texture : draw.type().textures())
                    pass.bindTexture(texture.sampler(), texture.view().get(), texture.filter());
                pass.setVertexBuffer(0, gpuVertices.slice());
                pass.setIndexBuffer(gpuIndices, IndexType.INT);
                pass.drawIndexed(draw.count(), 1, draw.first(), 0, 0);
            }
        }
    }

    private @Nullable ObjModel.Material cachedChosen;

    // The texture picked in the editor, with its LabPBR companions (checked once).
    private ObjModel.Material chosenMaterial() {
        if (cachedChosen == null) {
            ObjModel.TextureRef texture = null;
            if (texturePath != null && !texturePath.isBlank()) {
                try {
                    Path path = Path.of(texturePath);
                    if (!path.isAbsolute()) path = Minecraft.getInstance().gameDirectory.toPath().resolve(path);
                    texture = new ObjModel.TextureRef(path.toAbsolutePath().normalize(), null);
                } catch (RuntimeException ignored) {
                    // Not a usable path; falls back to white.
                }
            }
            cachedChosen = ObjModel.Material.of(texture);
        }
        return cachedChosen;
    }

    // A resource texture with no explicit maps goes straight to the texture manager (Iris finds its _n / _s itself).
    // Anything else is decoded once into an ObjPbrTexture, which hands its maps to Iris. A texture that fails to
    // load is cached as white, so it is reported once rather than every frame.
    private static ResourceLocation texture(ObjModel.Material material) {
        ObjModel.TextureRef ref = material.texture();
        if (ref == null) return white();
        if (ref.resource() != null && material.normal() == null && material.specular() == null) return ref.resource();
        TextureKey key = new TextureKey(ref, material.normal(), material.specular());
        ResourceLocation cached = TEXTURES.get(key);
        if (cached != null) return cached;
        ResourceLocation id;
        try {
            NativeImage image = ref.read();
            id = Mod.idFor("obj", key.toString());
            Minecraft.getInstance().getTextureManager().register(id,
                    new ObjPbrTexture(image, material.normal(), material.specular()));
        } catch (Exception exception) {
            Mod.LOGGER.warn("Could not load OBJ texture {}", ref, exception);
            id = white();
        }
        TEXTURES.put(key, id);
        return id;
    }

    private static ResourceLocation white() {
        if (!whiteLoaded) {
            NativeImage image = new NativeImage(1, 1, false);
            image.setPixelRGBA(0, 0, 0xFFFFFFFF);
            Minecraft.getInstance().getTextureManager().register(WHITE, new DynamicTexture(image));
            whiteLoaded = true;
        }
        return WHITE;
    }

    public static void clearTextures() {
        Minecraft minecraft = Minecraft.getInstance();
        TEXTURES.values().stream().filter(id -> !id.equals(WHITE)).forEach(minecraft.getTextureManager()::release);
        TEXTURES.clear();
        if (whiteLoaded) minecraft.getTextureManager().release(WHITE);
        whiteLoaded = false;
    }

    @Override
    public void discard() {
        frameDraws.clear();
        for (GpuBuffer buffer : new GpuBuffer[]{gpuVertices, gpuIndices}) {
            if (buffer != null) buffer.close();
        }
        gpuVertices = null;
        gpuIndices = null;
        super.discard();
    }
}
