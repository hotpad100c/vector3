package ml.mypals.vectorthree.mc.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.vectorthree.core.pose.EntityPose;
import ml.mypals.vectorthree.core.pose.PartTree;
import ml.mypals.vectorthree.mc.pose.EntityPoses;
import ml.mypals.vectorthree.mc.pose.PartRig;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A GeckoLib model's bones. A pose's values are on top of what the model and its animation give a bone (rotation in
 * degrees where the bone has radians, offset in model units), so a bone at rest is all zeros. GeckoLib keeps one set
 * of bone values per baked model, rewritten by its animation every draw; what a pose wrote is taken back at the next
 * draw if the animation left it alone.
 */
final class GeckoPartRig implements PartRig {
    private final PartTree tree;
    private final Map<String, GeoBone> bones = new LinkedHashMap<>();
    // The values a pose wrote into a bone, and the ones it replaced, as {rotX, rotY, rotZ, posX, posY, posZ}.
    private final Map<GeoBone, float[]> written = new IdentityHashMap<>(), replaced = new IdentityHashMap<>();

    GeckoPartRig(BakedGeoModel model) {
        PartTree.Builder builder = PartTree.builder();
        List<GeoBone> input = new ArrayList<>();
        for (GeoBone top : model.topLevelBones()) collect(top, -1, builder, input);
        tree = builder.build();
        for (int i = 0; i < input.size(); i++) bones.put(tree.nameOfInput(i), input.get(i));
    }

    private static void collect(GeoBone bone, int parent, PartTree.Builder builder, List<GeoBone> input) {
        int index = builder.add(bone.getName(), parent);
        input.add(bone);
        for (GeoBone child : bone.getChildBones()) collect(child, index, builder, input);
    }

    private static float[] values(GeoBone bone) {
        return new float[]{bone.getRotX(), bone.getRotY(), bone.getRotZ(), bone.getPosX(), bone.getPosY(), bone.getPosZ()};
    }

    @Override
    public boolean flipped() {
        return false;
    }

    @Override
    public void begin() {
        written.forEach((bone, wrote) -> {
            if (java.util.Arrays.equals(values(bone), wrote)) {
                float[] before = replaced.get(bone);
                bone.updateRotation(before[0], before[1], before[2]);
                bone.updatePosition(before[3], before[4], before[5]);
            }
        });
        written.clear();
        replaced.clear();
    }

    @Override
    public PartTree tree() {
        return tree;
    }

    @Override
    public void apply(EntityPose pose) {
        boolean absolute = pose.mode() == EntityPose.Mode.ABSOLUTE;
        for (Map.Entry<String, EntityPose.Limb> entry : pose.parts().entrySet()) {
            GeoBone bone = bones.get(entry.getKey());
            if (bone == null) continue;
            EntityPose.Limb limb = entry.getValue();
            if (!limb.active()) continue;
            BoneSnapshot rest = bone.getInitialSnapshot();
            replaced.putIfAbsent(bone, values(bone));
            if (limb.rotate()) {
                float x = limb.xRot() * Mth.DEG_TO_RAD, y = limb.yRot() * Mth.DEG_TO_RAD, z = limb.zRot() * Mth.DEG_TO_RAD;
                bone.updateRotation(absolute ? rest.getRotX() + x : bone.getRotX() + x,
                        absolute ? rest.getRotY() + y : bone.getRotY() + y, absolute ? rest.getRotZ() + z : bone.getRotZ() + z);
            }
            if (limb.move()) {
                bone.updatePosition(absolute ? rest.getOffsetX() + limb.x() : bone.getPosX() + limb.x(),
                        absolute ? rest.getOffsetY() + limb.y() : bone.getPosY() + limb.y(),
                        absolute ? rest.getOffsetZ() + limb.z() : bone.getPosZ() + limb.z());
            }
            written.put(bone, values(bone));
        }
    }

    @Override
    public Map<String, EntityPose.Limb> read() {
        Map<String, EntityPose.Limb> limbs = new LinkedHashMap<>();
        bones.forEach((name, bone) -> {
            BoneSnapshot rest = bone.getInitialSnapshot();
            float x = bone.getPosX() - rest.getOffsetX(), y = bone.getPosY() - rest.getOffsetY(), z = bone.getPosZ() - rest.getOffsetZ();
            boolean moved = Math.abs(x) > 1.0e-4f || Math.abs(y) > 1.0e-4f || Math.abs(z) > 1.0e-4f;
            limbs.put(name, new EntityPose.Limb(true, moved, (bone.getRotX() - rest.getRotX()) * Mth.RAD_TO_DEG,
                    (bone.getRotY() - rest.getRotY()) * Mth.RAD_TO_DEG, (bone.getRotZ() - rest.getRotZ()) * Mth.RAD_TO_DEG,
                    x, y, z));
        });
        return limbs;
    }

    @Override
    public Map<String, EntityPose.Limb> rest() {
        Map<String, EntityPose.Limb> limbs = new LinkedHashMap<>();
        bones.keySet().forEach(name -> limbs.put(name, EntityPose.Limb.NONE));
        return limbs;
    }

    @Override
    public Map<String, EntityPoses.Frame> frames(Matrix4f entityMatrix, Vec3 camera) {
        Map<String, EntityPoses.Frame> frames = new LinkedHashMap<>();
        bones.forEach((name, bone) -> {
            Matrix4f parent = new Matrix4f(entityMatrix);
            for (String ancestor : tree.ancestors(name)) place(parent, bones.get(ancestor), true);
            BoneSnapshot rest = bone.getInitialSnapshot();
            float tx = bone.getPosX() - rest.getOffsetX(), ty = bone.getPosY() - rest.getOffsetY(), tz = bone.getPosZ() - rest.getOffsetZ();
            float rx = bone.getRotX() - rest.getRotX(), ry = bone.getRotY() - rest.getRotY(), rz = bone.getRotZ() - rest.getRotZ();
            Vector3f pivot = parent.transformPosition(new Vector3f((bone.getPivotX() - bone.getPosX()) / 16f,
                    (bone.getPivotY() + bone.getPosY()) / 16f, (bone.getPivotZ() + bone.getPosZ()) / 16f));
            frames.put(name, new EntityPoses.Frame(new Vec3(pivot.x + camera.x, pivot.y + camera.y, pivot.z + camera.z),
                    EntityPoses.worldAxis(parent, new Vector3f(1, 0, 0)),
                    EntityPoses.worldAxis(parent, new Vector3f(0, 1, 0)),
                    EntityPoses.worldAxis(parent, new Vector3f(0, 0, 1)),
                    parent.determinant3x3() < 0,
                    rx * Mth.RAD_TO_DEG, ry * Mth.RAD_TO_DEG, rz * Mth.RAD_TO_DEG,
                    EntityPoses.worldStep(parent, -1, 0, 0), EntityPoses.worldStep(parent, 0, 1, 0),
                    EntityPoses.worldStep(parent, 0, 0, 1),
                    tx, ty, tz, new Quaternionf(), rest.getRotX() * Mth.RAD_TO_DEG, rest.getRotY() * Mth.RAD_TO_DEG,
                    rest.getRotZ() * Mth.RAD_TO_DEG));
        });
        return frames;
    }

    @Override
    public void transform(String part, PoseStack stack, boolean self) {
        Matrix4f pose = stack.last().pose();
        for (String ancestor : tree.ancestors(part)) place(pose, bones.get(ancestor), true);
        GeoBone target = bones.get(part);
        if (self && target != null) place(pose, target, false);
    }

    /** What GeckoLib's RenderUtil does to the pose stack for a bone: move, to the pivot, turn, scale, and back from it. */
    private void place(Matrix4f pose, GeoBone bone, boolean awayFromPivot) {
        pose.translate(-bone.getPosX() / 16f, bone.getPosY() / 16f, bone.getPosZ() / 16f);
        pose.translate(bone.getPivotX() / 16f, bone.getPivotY() / 16f, bone.getPivotZ() / 16f);
        pose.rotateZYX(bone.getRotZ(), bone.getRotY(), bone.getRotX());
        pose.scale(bone.getScaleX(), bone.getScaleY(), bone.getScaleZ());
        if (awayFromPivot) pose.translate(-bone.getPivotX() / 16f, -bone.getPivotY() / 16f, -bone.getPivotZ() / 16f);
    }
}
