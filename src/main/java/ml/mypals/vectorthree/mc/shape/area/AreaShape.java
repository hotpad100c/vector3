package ml.mypals.vectorthree.mc.shape.area;

import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.core.shape.ShapeState;
import ml.mypals.vectorthree.core.shape.area.AreaOptions;
import ml.mypals.vectorthree.core.shape.point.ShapePoint;
import ml.mypals.vectorthree.mc.compat.IrisCompat;
import ml.mypals.vectorthree.mc.gpu.Gpu;
import ml.mypals.vectorthree.mc.light.VoxelWorld;
import ml.mypals.vectorthree.mc.gpu.RenderPass;
import ml.mypals.vectorthree.mc.render.IrisBypassTarget;
import ml.mypals.vectorthree.mc.render.ScreenLayer;
import ml.mypals.ryansrenderingkit.builders.vertexBuilders.VertexBuilder;
import ml.mypals.ryansrenderingkit.shape.Shape;
import ml.mypals.ryansrenderingkit.shape.basics.tags.EmptyMesh;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.awt.Color;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;


public class AreaShape extends Shape implements EmptyMesh {
    protected final AreaGpuMesh solidMesh = new AreaGpuMesh();
    protected final AreaGpuMesh cutoutMesh = new AreaGpuMesh();
    protected final AreaTranslucentGpuMesh translucentMesh = new AreaTranslucentGpuMesh();
    // CPU-side, not a GPU mesh — see AreaBaker.Result's javadoc for why.
    private List<AreaBaker.OutlineVertex> outlineVertices = List.of();
    protected final String shapeId;
    protected int blockCount;
    private boolean outlineEnabled;
    private Vector4f outlineColor = new Vector4f(1, 1, 1, 1);
    private Vec3 localMin = new Vec3(-0.5, -0.5, -0.5);
    private Vec3 localMax = new Vec3(0.5, 0.5, 0.5);
    private Vec3 sourceCenter = Vec3.ZERO;
    private final Matrix4d localTransform = new Matrix4d();
    private final Matrix4d parentTransform = new Matrix4d();
    // Source-region world coordinates to destination world coordinates.
    private final Matrix4d destTransform = new Matrix4d();
    protected List<BlockEntity> blockEntities = List.of();
    private AABB sourceBounds;
    private AreaOptions options = AreaOptions.DEFAULT;
    private boolean projectionShown;
    private float projectionAlpha = 1.0f;
    private AreaProjection.Projection projection;
    // On the UI layer only the baked copy is drawn, flat on the screen; the source region stays in the world.
    private boolean screen;

    public AreaShape(ShapeState state, Color color, boolean seeThrough) {
        super(RenderingType.BATCH, transformer -> {}, color, Vec3.ZERO, seeThrough);
        this.shapeId = state.shapeId();
        updateTransform(state);
        bake(state);
        generateRawGeometry(false);
    }

    public int blockCount() {
        return blockCount;
    }

    public void updateTransform(ShapeState state) {
        localTransform.identity().translate(state.x(), state.y(), state.z())
                .rotateXYZ(Math.toRadians(state.pitch()), Math.toRadians(state.yaw()), Math.toRadians(state.roll()))
                .scale(state.scaleX(), state.scaleY(), state.scaleZ());
        updateDestTransform();
        outlineEnabled = state.outline();
        outlineColor = colorToVector4f(new Color(state.outlineColor(), true));
        options = AreaOptions.orDefault(state.areaOptions());
        screen = state.screen();
        projectionShown = state.visible() && ((state.color() >>> 24) & 0xFF) > 0;
        projectionAlpha = ((state.color() >>> 24) & 0xFF) / 255.0f;
        publishProjection();
    }

    public void setParentTransform(Matrix4fc parent) {
        Matrix4d next = new Matrix4d(parent);
        if (next.equals(parentTransform)) return;
        parentTransform.set(next);
        updateDestTransform();
        publishProjection();
    }

    protected Vec3 sourceCenter() {
        return sourceCenter;
    }

    /** Source-region world coordinates to destination world coordinates. */
    protected Matrix4d destTransform() {
        return new Matrix4d(destTransform);
    }

    /** What the meshes' coordinates are relative to, in source-region world coordinates. */
    protected Matrix4d meshToSource() {
        return new Matrix4d();
    }

    private void updateDestTransform() {
        destTransform.set(parentTransform).mul(localTransform).translate(-sourceCenter.x, -sourceCenter.y, -sourceCenter.z);
    }

    /** Tells the entity/particle mixins where this area carries its source region's contents. */
    private void publishProjection() {
        boolean wanted = !screen && sourceBounds != null && projectionShown
                && (options.projectEntities() || options.projectParticles());
        projection = wanted ? new AreaProjection.Projection(sourceBounds, new Matrix4d(destTransform),
                options.projectEntities(), options.projectParticles(), shapeId, projectionAlpha) : null;
        AreaProjection.set(shapeId, projection);
    }

    private BlockPos bakedMin = BlockPos.ZERO;
    private BlockPos bakedMax = BlockPos.ZERO;

    private void bake(ShapeState state) {
        List<ShapePoint> points = state.points();
        if (Minecraft.getInstance().level == null || points == null || points.size() < 2) return;

        Vec3 a = points.get(0).vec3(), b = points.get(1).vec3();
        Vec3 worldMin = new Vec3(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z));
        Vec3 worldMax = new Vec3(Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z));
        sourceCenter = worldMin.add(worldMax).scale(0.5);
        sourceBounds = new AABB(worldMin, worldMax);
        Vec3 halfSize = worldMax.subtract(worldMin).scale(0.5);
        localMin = halfSize.scale(-1);
        localMax = halfSize;

        bakedMin = BlockPos.containing(worldMin.x, worldMin.y, worldMin.z);
        bakedMax = BlockPos.containing(worldMax.x - 1.0e-6, worldMax.y - 1.0e-6, worldMax.z - 1.0e-6);
        rebakeRegion();
        updateDestTransform();
        publishProjection();
    }

    private Boolean bakedExtended;

    protected static boolean irisExtendsNow() {
        return IrisCompat.isPackInUse() && IrisCompat.isRenderingLevel() && !IrisCompat.skipExtension();
    }

    private void rebakeRegion() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        bakedExtended = irisExtendsNow();
        drawFailed = false;
        blockEntityDrawFailed = false;
        bakeContent(level, bakedMin, bakedMax);
        AreaSuppression.set(shapeId, bakedMin, bakedMax);
    }

    private long[] voxelCells = new long[0];
    private byte[] voxelKinds = new byte[0];
    private int bakeCount;

    private void collectVoxelCells(ClientLevel level, BlockPos min, BlockPos max) {
        long[] cells = new long[256];
        byte[] kinds = new byte[256];
        int count = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = min.getX(); x <= max.getX(); x++) {
            for (int y = min.getY(); y <= max.getY(); y++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    byte kind = VoxelWorld.kind(level.getBlockState(pos.set(x, y, z)));
                    if (kind == VoxelWorld.NOTHING) continue;
                    if (count == cells.length) {
                        cells = java.util.Arrays.copyOf(cells, count * 2);
                        kinds = java.util.Arrays.copyOf(kinds, count * 2);
                    }
                    cells[count] = BlockPos.asLong(x, y, z);
                    kinds[count++] = kind;
                }
            }
        }
        voxelCells = java.util.Arrays.copyOf(cells, count);
        voxelKinds = java.util.Arrays.copyOf(kinds, count);
        bakeCount++;
    }

    /** Whether the blocks it shows at its destination should count for light there (shadows and surface colour). */
    public boolean stampsLight() {
        return getClass() == AreaShape.class && !screen && projectionShown && enabled();
    }

    /** Changes whenever the cells or the place they are shown at change. */
    public long stampVersion() {
        return destTransform.hashCode() * 31L + bakeCount;
    }

    public Matrix4d stampTransform() {
        return new Matrix4d(destTransform);
    }

    public long[] stampCells() {
        return voxelCells;
    }

    public byte[] stampKinds() {
        return voxelKinds;
    }

    /** The opaque and cut-out blocks as drawn at the destination, through the given pipelines. */
    public void drawBlocks(RenderPass pass, ml.mypals.vectorthree.mc.gpu.RenderPipeline solid,
                           ml.mypals.vectorthree.mc.gpu.RenderPipeline cutout, Matrix4f view, Vec3 cameraPos) {
        Matrix4f modelView = new Matrix4f(view).mul(destinationModel(cameraPos));
        for (int layer = 0; layer < 2; layer++) {
            AreaGpuMesh mesh = layer == 0 ? solidMesh : cutoutMesh;
            if (mesh.isEmpty()) continue;
            pass.setPipeline(layer == 0 ? solid : cutout);
            pass.setUniform("ModelViewMat", modelView);
            pass.setUniform("ProjMat", RenderSystem.getProjectionMatrix());
            pass.setUniform("ModelOffset", 0f, 0f, 0f);
            pass.bindTexture("Sampler0", ml.mypals.vectorthree.mc.render.DrawType.view(TextureAtlas.LOCATION_BLOCKS),
                    ml.mypals.vectorthree.mc.gpu.GpuSampler.clamp(ml.mypals.vectorthree.mc.gpu.FilterMode.NEAREST));
            mesh.draw(pass);
        }
    }

    protected void bakeContent(ClientLevel level, BlockPos min, BlockPos max) {
        collectVoxelCells(level, min, max);
        AreaBaker baker = new AreaBaker();
        try {
            AreaBaker.Result result = baker.bake(level, min, max);
            solidMesh.upload(result.solidMesh());
            cutoutMesh.upload(result.cutoutMesh());
            translucentMesh.upload(result.translucentMesh());
            outlineVertices = result.outlineVertices();
            blockCount = result.blockCount();
            blockEntities = result.blockEntities();
        } finally {
            baker.close();
        }
    }

    /** Once per level frame, drawn or not: a subclass keeps its editor overlays up to date here. */
    protected void editorFrame() {}

    /** Runs before each draw is prepared; a subclass may rebuild its meshes here. */
    protected void beforePrepare() {}

    protected boolean hasContent() {
        return !solidMesh.isEmpty() || !cutoutMesh.isEmpty() || !translucentMesh.isEmpty();
    }

    protected boolean forceTranslucent() {
        return false;
    }

    private Matrix4f destinationModel(Vec3 cameraPos) {
        return new Matrix4f(new Matrix4d().translation(-cameraPos.x, -cameraPos.y, -cameraPos.z).mul(destTransform).mul(meshToSource()));
    }

    @Override
    protected void generateRawGeometry(boolean regenerate) {
        double minX = localMin.x, minY = localMin.y, minZ = localMin.z;
        double maxX = localMax.x, maxY = localMax.y, maxZ = localMax.z;
        modelVertexes = List.of(new Vec3(minX, minY, minZ), new Vec3(maxX, minY, minZ),
                new Vec3(maxX, maxY, minZ), new Vec3(minX, maxY, minZ),
                new Vec3(minX, minY, maxZ), new Vec3(maxX, minY, maxZ),
                new Vec3(maxX, maxY, maxZ), new Vec3(minX, maxY, maxZ));
        indexBuffer = new int[] {
                0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7,
                0, 1, 5, 0, 5, 4, 2, 3, 7, 2, 7, 6,
                1, 2, 6, 1, 6, 5, 0, 3, 7, 0, 7, 4};
    }

    private boolean drawFailed;
    private boolean blockEntityDrawFailed;
    protected boolean frameTranslucent;
    private final Matrix4f frameModelView = new Matrix4f(), frameFogModel = new Matrix4f();
    private float[] frameColor = {1, 1, 1, 1};

    @Override
    protected void drawInternal(VertexBuilder builder) {
        editorFrame();
        boolean onScreen = ScreenLayer.isRendering();
        if (!enabled() || screen != onScreen) return;
        if (AreaSuppression.consumeDirty(shapeId) || (bakedExtended != null && bakedExtended != irisExtendsNow())) {
            rebakeRegion();
        }
        if (baseColor.getAlpha() == 0) return;
        beforePrepare();
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Matrix4f model = onScreen
                ? ScreenLayer.origin().mul(new Matrix4f(new Matrix4d(destTransform).mul(meshToSource())))
                : destinationModel(cameraPos);
        if (hasContent() && !drawFailed) {
            drawSafely(() -> {
                // No fog on the UI layer: a zero fog transform puts every vertex at distance 0.
                prepareMesh(model, onScreen ? new Matrix4f().zero() : model, true);
                RenderTarget target = IrisBypassTarget.targetFor(Minecraft.getInstance().getMainRenderTarget(), "Area");
                try (RenderPass pass = Gpu.device().createCommandEncoder().createRenderPass(
                        () -> "vector3_area", Gpu.color(target), Optional.empty(), Gpu.depth(target), OptionalDouble.empty())) {
                    drawOpaqueMeshes(pass);
                    drawTranslucentMesh(pass);
                }
            });
        }
        if (!blockEntities.isEmpty() && !blockEntityDrawFailed) {
            try {
                renderBlockEntities(model);
            } catch (Exception exception) {
                blockEntityDrawFailed = true;
                Mod.LOGGER.warn("AreaShape block entity draw failed, pausing them until the next rebake", exception);
            }
        }
        if (!onScreen && hasOutline()) submitOutline(cameraPos);
    }

    protected void renderBlockEntities(Matrix4f model) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockEntityRenderDispatcher dispatcher = minecraft.getBlockEntityRenderDispatcher();
        float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        float alpha = baseColor.getAlpha() / 255f;
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        MultiBufferSource source = alpha < 1.0f ? new AreaTintedBuffers(buffers, alpha) : buffers;
        Matrix4f linear = new Matrix4f(model).setTranslation(0, 0, 0);
        AreaSuppression.bypassing(() -> {
            for (BlockEntity blockEntity : blockEntities) {
                BlockEntityRenderer<BlockEntity> renderer = dispatcher.getRenderer(blockEntity);
                if (renderer == null || !blockEntity.hasLevel() || !blockEntity.getType().isValid(blockEntity.getBlockState())) continue;
                BlockPos pos = blockEntity.getBlockPos();
                Vector3f destPos = model.transformPosition(new Vector3f(pos.getX(), pos.getY(), pos.getZ()), new Vector3f());
                PoseStack poseStack = new PoseStack();
                poseStack.translate(destPos.x, destPos.y, destPos.z);
                poseStack.mulPose(linear);
                renderer.render(blockEntity, partialTick, poseStack, source, LevelRenderer.getLightColor(blockEntity.getLevel(), pos),
                        OverlayTexture.NO_OVERLAY);
            }
        });
    }

    protected void prepareMesh(Matrix4f model, Matrix4f fogModel, boolean ownShader) {
        frameModelView.set(RenderSystem.getModelViewMatrix()).mul(model);
        frameFogModel.set(fogModel);
        Vector4f colorModulator = colorToVector4f(baseColor);
        frameColor = new float[]{colorModulator.x(), colorModulator.y(), colorModulator.z(), colorModulator.w()};
        frameTranslucent = colorModulator.w() < 1.0f || forceTranslucent();
        if (!translucentMesh.isEmpty()) {
            translucentMesh.resort(new Matrix4f(model).invert().transformPosition(new Vector3f()));
        }
    }

    private void drawSafely(Runnable draw) {
        if (drawFailed) return;
        try {
            draw.run();
        } catch (Exception exception) {
            drawFailed = true;
            Mod.LOGGER.warn("AreaShape draw failed, pausing its draws until the next rebake", exception);
        }
    }

    protected void drawTranslucentMesh(RenderPass pass) {
        if (translucentMesh.isEmpty()) return;
        AreaRenderType.begin(pass, AreaRenderType.plain(AreaRenderType.Layer.TRANSLUCENT), frameModelView, frameFogModel, frameColor);
        translucentMesh.draw(pass);
    }

    protected void drawOpaqueMeshes(RenderPass pass) {
        if (!solidMesh.isEmpty()) {
            AreaRenderType.begin(pass, AreaRenderType.plain(frameTranslucent ? AreaRenderType.Layer.TRANSLUCENT : AreaRenderType.Layer.SOLID),
                    frameModelView, frameFogModel, frameColor);
            solidMesh.draw(pass);
        }
        if (!cutoutMesh.isEmpty()) {
            AreaRenderType.begin(pass, AreaRenderType.plain(frameTranslucent ? AreaRenderType.Layer.TRANSLUCENT : AreaRenderType.Layer.CUTOUT),
                    frameModelView, frameFogModel, frameColor);
            cutoutMesh.draw(pass);
        }
    }

    /** Whether this shape has outline content to contribute this frame; checked by AreaOutlineSubmitMixin. */
    public boolean hasOutline() {
        return !screen && outlineEnabled && !outlineVertices.isEmpty();
    }

    /** Replays the outline into the entity outline buffer of the game, which composites it as a glowing silhouette. */
    private void submitOutline(Vec3 cameraPos) {
        var outlineBuffers = Minecraft.getInstance().renderBuffers().outlineBufferSource();
        outlineBuffers.setColor(Math.round(outlineColor.x() * 255), Math.round(outlineColor.y() * 255),
                Math.round(outlineColor.z() * 255), Math.round(outlineColor.w() * 255));
        VertexConsumer consumer = outlineBuffers.getBuffer(RenderType.outline(TextureAtlas.LOCATION_BLOCKS));
        Matrix4f pose = destinationModel(cameraPos);
        for (AreaBaker.OutlineVertex v : outlineVertices) consumer.addVertex(pose, v.x(), v.y(), v.z()).setColor(-1).setUv(v.u(), v.v());
        AreaOutlines.requested();
    }

    protected static Vector4f colorToVector4f(Color color) {
        return new Vector4f(color.getRed() / 255f, color.getGreen() / 255f,
                color.getBlue() / 255f, color.getAlpha() / 255f);
    }

    @Override
    public void discard() {
        AreaSuppression.clear(shapeId);
        AreaProjection.clear(shapeId);
        solidMesh.close();
        cutoutMesh.close();
        translucentMesh.close();
        super.discard();
    }
}
