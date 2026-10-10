package ml.mypals.vectorthree.mc.pose;

import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.vectorthree.core.pose.EntityPose;
import ml.mypals.vectorthree.core.pose.PartTree;
import ml.mypals.vectorthree.mc.camera.PreviewPass;
import ml.mypals.vectorthree.mc.compat.IrisCompat;
import ml.mypals.vectorthree.mc.render.ScreenLayer;
import ml.mypals.vectorthree.mixin.minecraft.pose.AgeableListModelInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Applies entity pose keyframes while models are drawn. Poses are collected from the keyframes on the render thread
 * (begin / request / finish, like LookToCamera), one per track in track order. When the first part of a model is
 * drawn for an entity (the model has been set up by then), its tree of parts takes the entity's poses in that order, so
 * everything attached follows. Each model (the entity's own, an armour, a cape, an elytra) is posed on its own.
 */
public final class EntityPoses {
    private static final Map<UUID, List<EntityPose>> pending = new HashMap<>();
    private static Map<UUID, List<EntityPose>> current = Map.of();
    private static final Set<UUID> snapshotRequests = new HashSet<>();
    private static final Map<UUID, Map<String, EntityPose.Limb>> snapshots = new HashMap<>();
    private static final Map<ModelPart, PartRig> RIGS = new WeakHashMap<>();
    private static final Map<UUID, Preview> previews = new HashMap<>();

    /** {@code replacement} shown in place of the track pose {@code original} (by identity), or on top if absent. */
    private record Preview(EntityPose original, EntityPose replacement) {}

    /**
     * Where a part sits this frame: its pivot, and the world axes of its parent's space (a rotation of the part is
     * a turn about one of them, and the three stand square to each other).
     * {@code moveX..Z}: the world displacement of one unit of offset; {@code x..z}, {@code xRot..zRot}: the part's own
     * offset from rest and rotation, without what a joint carries to it, which is {@code carry}, a turn of the part
     * on top of those; {@code baseXRot..} is what the model turns the part by before its rotation.
     */
    public record Frame(Vec3 pivot, Vec3 xAxis, Vec3 yAxis, Vec3 zAxis, boolean mirrored, float xRot, float yRot, float zRot,
                        Vec3 moveX, Vec3 moveY, Vec3 moveZ, float x, float y, float z,
                        Quaternionf carry, float baseXRot, float baseYRot, float baseZRot) {}

    private static volatile @Nullable UUID watched;
    private static volatile Map<String, Frame> watchedFrames = Map.of();

    private EntityPoses() {}

    /** The entity whose part frames {@link #watchedFrames} should follow, or null. */
    public static void watch(@Nullable UUID entity) {
        if (!Objects.equals(watched, entity)) watchedFrames = Map.of();
        watched = entity;
    }

    public static boolean isWatched(UUID entity) {
        return entity.equals(watched);
    }

    public static void publishFrames(UUID entity, Map<String, Frame> frames) {
        if (entity.equals(watched)) watchedFrames = frames;
    }

    /**
     * A part's frame for a model that is not a vanilla one: {@code parentMatrix} takes the part's parent space to
     * camera-relative world, {@code pivot} is where the part turns (in that space), rotations in degrees, offsets in
     * the parent's units.
     */
    public static Frame frame(Matrix4f parentMatrix, Vector3f pivot, float[] rotation, float[] offset, Vec3 camera) {
        Vector3f at = parentMatrix.transformPosition(new Vector3f(pivot));
        return new Frame(new Vec3(at.x + camera.x, at.y + camera.y, at.z + camera.z),
                worldAxis(parentMatrix, new Vector3f(1, 0, 0)),
                worldAxis(parentMatrix, new Vector3f(0, 1, 0)),
                worldAxis(parentMatrix, new Vector3f(0, 0, 1)),
                parentMatrix.determinant3x3() < 0,
                rotation[0], rotation[1], rotation[2],
                worldStep(parentMatrix, 16, 0, 0), worldStep(parentMatrix, 0, 16, 0), worldStep(parentMatrix, 0, 0, 16),
                offset[0], offset[1], offset[2], new Quaternionf(), 0, 0, 0);
    }

    public static Map<String, Frame> watchedFrames() {
        return watchedFrames;
    }

    public static void begin() {
        pending.clear();
    }

    /** Called once per track, in track order; several tracks may pose one entity. */
    public static void request(EntityPose pose) {
        if (pose.entity() != null) pending.computeIfAbsent(pose.entity(), entity -> new ArrayList<>()).add(pose);
    }

    public static void finish() {
        Map<UUID, List<EntityPose>> next = new HashMap<>();
        pending.forEach((entity, poses) -> next.put(entity, List.copyOf(poses)));
        current = next;
    }

    public static void clear() {
        previews.clear();
        pending.clear();
        current = Map.of();
        snapshotRequests.clear();
        snapshots.clear();
        MODEL_MATRICES.clear();
        DRAWN_RIGS.clear();
        drawing = null;
    }

    private static @Nullable UUID identity;

    /** Draws under another UUID: a projected entity poses as its shape (see ProjectedEntityShape). */
    public static <T> T asIdentity(UUID uuid, java.util.function.Supplier<T> draw) {
        UUID previous = identity;
        identity = uuid;
        try {
            return draw.get();
        } finally {
            identity = previous;
        }
    }

    /** Whose poses an entity being drawn takes: the projecting shape's when it has any, else its own. */
    public static UUID poseIdentity(UUID own) {
        UUID override = identity;
        return override == null || get(override).isEmpty() && !get(own).isEmpty() ? own : override;
    }

    public static List<EntityPose> get(UUID entity) {
        List<EntityPose> poses = current.isEmpty() ? List.of() : current.getOrDefault(entity, List.of());
        Preview preview = previews.isEmpty() ? null : previews.get(entity);
        if (preview == null) return poses;
        List<EntityPose> shown = new ArrayList<>(poses);
        int index = -1;
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i) == preview.original()) index = i;
        }
        if (index >= 0) shown.set(index, preview.replacement());
        else shown.add(preview.replacement());
        return shown;
    }

    /**
     * Shows {@code replacement} instead of the track pose {@code original} until cleared, e.g. while a gizmo drags;
     * the other tracks keep applying around it.
     */
    public static void preview(@Nullable UUID entity, EntityPose original, @Nullable EntityPose replacement) {
        if (entity == null) return;
        if (replacement == null) previews.remove(entity);
        else previews.put(entity, new Preview(original, replacement));
    }

    public static void clearPreview(@Nullable UUID entity) {
        if (entity != null) previews.remove(entity);
    }

    /** Asks for the entity's animated pose on its next frame; poll with {@link #takeSnapshot}. */
    public static void requestSnapshot(UUID entity) {
        snapshotRequests.add(entity);
        snapshots.remove(entity);
    }

    public static @Nullable Map<String, EntityPose.Limb> takeSnapshot(UUID entity) {
        return snapshots.remove(entity);
    }

    public static boolean snapshotPending(UUID entity) {
        return snapshotRequests.contains(entity);
    }

    /** The entity being drawn, how it is placed (camera-relative origin), and the models already posed for it. */
    private static final class Draw {
        final Entity entity;
        final Matrix4f inverseOrigin;
        final Vec3 camera;
        final Set<ModelPart> posed = Collections.newSetFromMap(new IdentityHashMap<>());
        boolean modelSeen;

        Draw(Entity entity, Matrix4f inverseOrigin, Vec3 camera) {
            this.entity = entity;
            this.inverseOrigin = inverseOrigin;
            this.camera = camera;
        }
    }

    private static final Map<UUID, Matrix4f> MODEL_MATRICES = new HashMap<>();
    private static final Map<UUID, PartRig> DRAWN_RIGS = new HashMap<>();
    private static @Nullable Draw drawing;

    /** {@code origin}: the pose at the entity's position (camera-relative), before its renderer adds anything. */
    public static void beginEntityDraw(Entity entity, Matrix4f origin, Vec3 camera) {
        drawing = new Draw(entity, origin.invert(new Matrix4f()), camera);
    }

    public static void endEntityDraw() {
        drawing = null;
    }

    private static boolean mainView() {
        return !PreviewPass.isRendering() && !IrisCompat.isRenderingShadowPass() && !ScreenLayer.isRendering();
    }

    /**
     * Every vanilla model part that is drawn. The first part drawn of a model, whichever it is, finds the model set up
     * and not yet posed: it takes the entity's poses, and the first model drawn for an entity (its own) is
     * remembered for the gizmo and for pending snapshots.
     */
    public static void partDrawn(ModelPart part, PoseStack stack) {
        Draw draw = drawing;
        if (draw == null) return;
        PartRoots.Link link = PartRoots.link(part);
        if (link == null || !draw.posed.add(link.root())) return;
        PartRig rig = RIGS.computeIfAbsent(link.root(), VanillaPartRig::new);
        boolean own = !draw.modelSeen;
        draw.modelSeen = true;
        rigPosed(rig, draw.entity, new DrawInfo(draw.inverseOrigin, draw.camera, mainView()), new Matrix4f(stack.last().pose()), own);
    }

    /** A model whose parts were just copied from the entity's own: they carry its poses already, and are not posed again. */
    public static void inherited(ModelPart part) {
        Draw draw = drawing;
        ModelPart root = PartRoots.rootOf(part);
        if (draw != null && root != null) draw.posed.add(root);
    }

    /** How an entity is being dispatched, for a rig whose bones are only set up when the draw runs (GeckoLib's). */
    public record DrawInfo(Matrix4f inverseOrigin, Vec3 camera, boolean main) {}

    /** The dispatch {@code entity} is part of right now, or null if it is not the entity being drawn. */
    public static @Nullable DrawInfo drawing(Entity entity) {
        Draw current = drawing;
        if (current == null || current.entity != entity) return null;
        return new DrawInfo(current.inverseOrigin, current.camera, mainView());
    }

    /**
     * Called when a rig's parts are set up for a draw, with the matrix of the model that is drawn: applies the
     * entity's poses, and (for the entity's own model) reports the rig to the gizmo, pending snapshots and part mounts.
     */
    public static void rigPosed(PartRig rig, Entity entity, @Nullable DrawInfo draw, Matrix4f pose, boolean own) {
        boolean main = draw != null && draw.main();
        UUID identity = poseIdentity(entity.getUUID());
        rig.begin();
        if (main && own && snapshotRequests.remove(identity)) snapshots.put(identity, rig.read());
        for (EntityPose entityPose : get(identity)) rig.apply(entityPose);
        rig.end();
        if (!main || !own) return;
        DRAWN_RIGS.put(entity.getUUID(), rig);
        MODEL_MATRICES.put(entity.getUUID(), draw.inverseOrigin().mul(pose, new Matrix4f()));
        if (identity.equals(watched)) watchedFrames = rig.frames(new Matrix4f(pose), draw.camera());
    }

    /** The rig last drawn for the entity as its own model. */
    static @Nullable PartRig drawnRig(UUID entity) {
        return DRAWN_RIGS.get(entity);
    }

    /** The matrix of the entity's own model relative to the entity, the last time it was drawn. */
    static @Nullable Matrix4f seenMatrix(UUID entity) {
        return MODEL_MATRICES.get(entity);
    }

    /** The entity's model parts at rest (disabled), root first, or an empty map when it has no posable model. */
    public static Map<String, EntityPose.Limb> restPose(@Nullable Entity entity) {
        PartRig rig = rig(entity);
        return rig == null ? Map.of() : rig.rest();
    }

    /** How the entity's model parts hang from one another, or an empty tree when it has no posable model. */
    public static PartTree tree(@Nullable Entity entity) {
        return tree(entity, false);
    }

    /** As {@link #tree(Entity)}, with {@code joints} the parts the model lists side by side but that are joined hang together too. */
    public static PartTree tree(@Nullable Entity entity, boolean joints) {
        PartRig rig = rig(entity);
        return rig == null ? PartTree.EMPTY : joints ? rig.jointTree() : rig.tree();
    }

    static @Nullable PartRig rig(@Nullable Entity entity) {
        if (entity == null) return null;
        EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        ModelPart root = renderer instanceof LivingEntityRenderer<?, ?> living ? rootOf(living.getModel()) : null;
        return root == null ? DRAWN_RIGS.get(entity.getUUID()) : rig(root);
    }

    /** The root a model was baked under, or null when it can't be told. */
    public static @Nullable ModelPart rootOf(Model model) {
        if (model instanceof HierarchicalModel<?> hierarchical) return hierarchical.root();
        List<ModelPart> parts = new ArrayList<>();
        if (model instanceof ListModel<?> list) list.parts().forEach(parts::add);
        else if (model instanceof AgeableListModel<?> ageable) {
            ((AgeableListModelInvoker) ageable).vector3$headParts().forEach(parts::add);
            ((AgeableListModelInvoker) ageable).vector3$bodyParts().forEach(parts::add);
        }
        for (ModelPart part : parts) {
            ModelPart root = PartRoots.rootOf(part);
            if (root != null) return root;
        }
        return null;
    }

    public static Vec3 worldStep(Matrix4f matrix, float x, float y, float z) {
        Vector3f world = matrix.transformDirection(new Vector3f(x / 16f, y / 16f, z / 16f));
        return new Vec3(world.x, world.y, world.z);
    }

    public static Vec3 worldAxis(Matrix4f matrix, Vector3f local) {
        Vector3f world = matrix.transformDirection(local).normalize();
        return new Vec3(world.x, world.y, world.z);
    }

    // The tree of parts is worked out once per baked root.
    static PartRig rig(ModelPart root) {
        return RIGS.computeIfAbsent(root, VanillaPartRig::new);
    }
}
