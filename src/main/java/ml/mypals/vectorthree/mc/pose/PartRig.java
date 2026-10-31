package ml.mypals.vectorthree.mc.pose;

import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.vectorthree.core.pose.EntityPose;
import ml.mypals.vectorthree.core.pose.PartTree;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Map;

public interface PartRig {
    PartTree tree();

    default PartTree jointTree() {
        return tree();
    }

    default void begin() {}

    void apply(EntityPose pose);

    Map<String, EntityPose.Limb> read();

    Map<String, EntityPose.Limb> rest();

    Map<String, EntityPoses.Frame> frames(Matrix4f entityMatrix, Vec3 camera);

    void transform(String part, PoseStack stack, boolean self);
}
