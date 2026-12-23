package ml.mypals.vectorthree.mc.light;

import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.vectorthree.mc.compat.EmfCompat;
import ml.mypals.vectorthree.mc.pose.EntityPoses;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** Collects the boxes an entity's posed model is made of, each as the matrix that takes a unit cube onto it. */
final class EntityParts implements SubmitNodeCollector {
    private static final float THIN = 0.01f;
    private static final Direction[] FACES = Arrays.copyOf(Direction.values(), 7);

    private final List<Matrix4f> parts = new ArrayList<>();
    private final Set<Model<?>> seen = Collections.newSetFromMap(new IdentityHashMap<>());

    private EntityParts() {}

    /** The parts relative to the camera. */
    static List<Matrix4f> of(Entity entity, Vec3 camera, float partial) {
        Minecraft minecraft = Minecraft.getInstance();
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        EntityRenderState state = dispatcher.extractEntity(entity, partial);
        EntityParts collector = new EntityParts();
        dispatcher.submit(state, minecraft.gameRenderer.gameRenderState().levelRenderState.cameraRenderState,
                state.x - camera.x, state.y - camera.y, state.z - camera.z, new PoseStack(), collector);
        return collector.parts;
    }

    private void add(Matrix4f pose, ModelPart.Cube cube) {
        // The cube's own bounds leave out how far layers such as sleeves and armour are puffed up.
        Vector3f low = new Vector3f(Float.MAX_VALUE), high = new Vector3f(-Float.MAX_VALUE);
        for (ModelPart.Polygon polygon : cube.polygons)
            for (ModelPart.Vertex vertex : polygon.vertices()) {
                Vector3f corner = new Vector3f(vertex.worldX(), vertex.worldY(), vertex.worldZ());
                low.min(corner);
                high.max(corner);
            }
        if (low.x <= high.x) add(pose, low, high);
    }

    private void add(Matrix4f pose, Vector3f low, Vector3f high) {
        Vector3f size = new Vector3f(high).sub(low);
        size.max(new Vector3f(THIN));
        Matrix4f part = new Matrix4f(pose).translate(low).scale(size);
        if (Math.abs(part.determinant3x3()) > 1e-9f) parts.add(part);
    }

    @Override
    public OrderedSubmitNodeCollector order(int order) { return this; }

    @Override
    public <S> void submitModel(Model<? super S> model, S state, PoseStack poseStack, RenderType renderType,
            int light, int overlay, int color, UvMapping uvMapping, int outlineColor) {
        // Overlays such as glowing eyes submit the same model again.
        if (!seen.add(model)) return;
        model.setupAnim(state);
        EntityPoses.afterSetupAnim(model, state, false);
        model.root().visit(poseStack, (pose, path, index, cube) -> add(pose.pose(), cube));
        EmfCompat.posed(model, null);
    }

    @Override
    public void submitBlockModel(PoseStack poseStack, RenderType renderType, List<BlockStateModelPart> models,
            int[] tints, int light, int overlay, int outlineColor) {
        Vector3f low = new Vector3f(Float.MAX_VALUE), high = new Vector3f(-Float.MAX_VALUE);
        for (BlockStateModelPart model : models)
            for (Direction face : FACES)
                for (BakedQuad quad : model.getQuads(face))
                    for (int i = 0; i < 4; i++) {
                        Vector3fc corner = quad.position(i);
                        low.min(corner);
                        high.max(corner);
                    }
        if (low.x <= high.x) add(poseStack.last().pose(), low, high);
    }

    @Override public void submitItem(PoseStack poseStack, ItemDisplayContext context, int light, int overlay,
            int outlineColor, int[] tints, ItemQuads quads, ItemStackRenderState.FoilType foilType) {}
    @Override public void submitCustomGeometry(PoseStack poseStack, RenderType type, CustomGeometryRenderer renderer) {}
    @Override public void submitText(PoseStack poseStack, float x, float y, FormattedCharSequence text, boolean shadow,
            Font.DisplayMode mode, int light, int color, int backgroundColor, int outlineColor) {}
    @Override public void submitTextBackground(PoseStack poseStack, float x0, float y0, float x1, float y1, int color,
            Font.DisplayMode mode, int light) {}
    @Override public void submitShadow(PoseStack poseStack, float radius, List<EntityRenderState.ShadowPiece> pieces) {}
    @Override public void submitNameTag(PoseStack poseStack, Vec3 offset, int y, Component name, boolean seeThrough,
            int light, CameraRenderState camera) {}
    @Override public void submitFlame(PoseStack poseStack, EntityRenderState state, Quaternionf rotation) {}
    @Override public void submitLeash(PoseStack poseStack, EntityRenderState.LeashState leash) {}
    @Override public <S> void submitCrumblingOverlay(Model<? super S> model, S state, PoseStack poseStack,
            RenderType renderType, int light, int overlay, int color, ModelFeatureRenderer.CrumblingOverlay crumbling) {}
    @Override public void submitMovingBlock(PoseStack poseStack, MovingBlockRenderState state, int outlineColor) {}
    @Override public void submitBreakingBlockModel(PoseStack poseStack, List<BlockStateModelPart> parts, int progress,
            boolean flag) {}
    @Override public void submitShapeOutline(PoseStack poseStack, VoxelShape shape, RenderType type, int color,
            float width, boolean flag) {}
    @Override public void submitQuadParticleGroup(QuadParticleRenderState state) {}
    @Override public void submitGizmoPrimitives(DrawableGizmoPrimitives.Group group, CameraRenderState camera,
            boolean flag) {}
}
