package ml.mypals.vectorthree.mc.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import ml.mypals.vectorthree.mc.pose.EntityPoses;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.event.GeoRenderEvent;

import java.util.Map;
import java.util.WeakHashMap;

final class GeckoLibHooks {
    private static final Map<BakedGeoModel, GeckoPartRig> RIGS = new WeakHashMap<>();

    private GeckoLibHooks() {}

    static void register() {
        GeoRenderEvent.Entity.Pre.EVENT.register(event -> poseDraw(event.getEntity(), event.getModel(), event.getPoseStack()));
        GeoRenderEvent.ReplacedEntity.Pre.EVENT.register(event ->
                poseDraw(event.getReplacedEntity(), event.getModel(), event.getPoseStack()));
    }

    /** @return true: the draw goes on */
    private static boolean poseDraw(Entity entity, BakedGeoModel model, PoseStack poseStack) {
        if (entity == null) return true;
        GeckoPartRig rig = RIGS.computeIfAbsent(model, GeckoPartRig::new);
        EntityPoses.rigPosed(rig, entity, EntityPoses.drawing(entity), new Matrix4f(poseStack.last().pose()), true);
        return true;
    }
}
