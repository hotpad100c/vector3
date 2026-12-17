package ml.mypals.vectorthree.mc.compat;

import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mc.pose.EntityPoses;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import traben.entity_model_features.EMFAnimationApi;
import traben.entity_model_features.models.animation.state.EMFBipedPose;

final class EmfHooks {
    private EmfHooks() {}

    static void register() {
        try {
            EMFAnimationApi.registerAnimationHook(new EMFAnimationApi.EMFAnimationHook() {
                @Override
                public void onAnimationEnd(AnimationContext context, boolean cancelled) {
                    Model<?> model = EmfCompat.model;
                    if (model != null && model.root() == context.animatingModelRoot()) repose(model);
                }

                @Override
                public void onBipedPoseCopyEnd(EMFBipedPose pose, HumanoidModel<?> target, boolean cancelled) {
                    if (target == EmfCompat.model) repose(target);
                }
            });
        } catch (Exception e) {
            Mod.LOGGER.warn("Could not hook into Entity Model Features animations", e);
        }
    }

    private static void repose(Model<?> model) {
        Object state = EmfCompat.state;
        if (state != null) EntityPoses.afterSetupAnim(model, state, false);
    }
}
